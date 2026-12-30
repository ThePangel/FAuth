package thepangel.fauth;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientEncryptionResponse;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientLoginStart;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerApplyOptions;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerDisconnect;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerEncryptionRequest;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerLoginSuccess;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.services.ProfileResult;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.kyori.adventure.text.Component;
import net.minecraft.SharedConstants;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.login.ConnectionOptionsPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.crypto.*;
import org.bukkit.Bukkit;
import org.geysermc.floodgate.api.FloodgateApi;
import thepangel.fauth.core.LoginType;

import javax.crypto.SecretKey;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.spec.X509EncodedKeySpec;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static thepangel.fauth.FAuth.LOGGER;

public class Listener implements PacketListener {
    public static final AttributeKey<LoginType.ClientType> AUTH_TYPE = AttributeKey.valueOf("fauth:auth_type");
    public static final AttributeKey<String> NAME = AttributeKey.valueOf("fauth:name");
    public static final AttributeKey<Boolean> VERIFIED = AttributeKey.valueOf("fauth:verified");
    public static final AttributeKey<SessionKeyExchange> KEY_EXCHANGE = AttributeKey.valueOf("fauth:key_exchange");
    public static final AttributeKey<SessionKeys> PENDING_KEYS = AttributeKey.valueOf("fauth:pending_keys");
    public static final AttributeKey<StreamCryptoUtils.IVPair> PENDING_IV_KEYS = AttributeKey.valueOf("fauth:pending_iv_keys");
    public static final AttributeKey<GameProfile> PENDING_PROFILE = AttributeKey.valueOf("fauth:pending_profile");
    public static final AttributeKey<WrapperLoginServerLoginSuccess> INITIAL_SUCCESS = AttributeKey.valueOf("fauth:initial_success");

    public static ConcurrentHashMap<UUID, LoginType.ClientType> is_type = new ConcurrentHashMap<>();

    MinecraftServer server = MinecraftServer.getServer();
    int compressionThreshold = server.getCompressionThreshold();

    private void fauth$logType(UserProfile profile, LoginType.ClientType type) {
        LOGGER.info("FAuth: Type is {}", type);
        LOGGER.info("UUID is {}", profile.getUUID());
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        Channel channel = (Channel) event.getUser().getChannel();
        Connection connection = channel.pipeline().get(Connection.class);

        if (event.getPacketType() == PacketType.Login.Client.LOGIN_START) {
            channel.attr(VERIFIED).set(false);
            WrapperLoginClientLoginStart packet = new WrapperLoginClientLoginStart(event);

            packet.getPlayerUUID().ifPresent(uuid -> {
                channel.attr(AUTH_TYPE).set(LoginType.checkUUID(uuid));
                if (channel.attr(AUTH_TYPE).get().equals(LoginType.ClientType.OFFLINE)) {
                    channel.attr(NAME).set(FAuth.PREFIX + packet.getUsername());
                    packet.setUsername(FAuth.PREFIX + packet.getUsername());
                    event.markForReEncode(true);
                } else {
                    channel.attr(NAME).set(packet.getUsername());
                }
            });

        }

        if (event.getPacketType() == PacketType.Login.Client.ENCRYPTION_RESPONSE) {
            event.setCancelled(true);
            WrapperLoginClientEncryptionResponse packet = new WrapperLoginClientEncryptionResponse(event);

            final SessionKeys sessionKeys;
            try {
                PublicPeerInfo clientInfo = new PublicPeerInfo(KeyFactory.getInstance("XDH").generatePublic(new X509EncodedKeySpec(packet.getClientKeyBytes())), channel.attr(NAME).get());
                sessionKeys = channel.attr(KEY_EXCHANGE).get().createSessionKeys(clientInfo);
                byte[] computedSignature = sessionKeys.computeIntegrityDigest();
                if (!MessageDigest.isEqual(computedSignature, packet.getSignature())) {
                    LOGGER.warn("Signature mismatch, potential tampering detected!");
                    throw new IllegalStateException();
                }

                channel.attr(PENDING_IV_KEYS).set((new StreamCryptoUtils.IVGenerator(computedSignature)).generatePair());
            } catch (Exception e) {
                throw new IllegalStateException("Protocol error", e);
            }

            SocketAddress remoteAddr = event.getAddress();

            if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.PREMIUM) {
                if (remoteAddr instanceof InetSocketAddress inet && inet.getAddress() != null) {
                    String name = Objects.requireNonNull(channel.attr(NAME).get(), "Player name not initialized");
                    try {
                        ProfileResult result = server.services().sessionService().hasJoinedServer(name, sessionKeys.computeKeysAuthenticationDigest(), inet.getAddress());
                        if (result != null) {
                            GameProfile profile = result.profile();
                            channel.attr(PENDING_PROFILE).set(profile);
                            LOGGER.info("UUID of player {} is {}", profile.name(), profile.id());
                            is_type.put(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(AUTH_TYPE).get());
                            fauth$logType(new UserProfile(profile.id(), profile.name()), channel.attr(AUTH_TYPE).get());
                            channel.attr(PENDING_KEYS).set(sessionKeys);
                            WrapperLoginServerApplyOptions options_packet = new WrapperLoginServerApplyOptions((byte) 1);
                            event.getUser().sendPacket(options_packet);
                        }
                    } catch (AuthenticationUnavailableException e) {
                        WrapperLoginServerDisconnect disconnect_packet = new WrapperLoginServerDisconnect(Component.translatable("Failed Mojang Verification"));
                        event.getUser().sendPacket(disconnect_packet);

                    }
                }
            } else if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.OFFLINE) {

                WrapperLoginServerLoginSuccess success_packet = new WrapperLoginServerLoginSuccess(new UserProfile(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(NAME).get()));
                is_type.put(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(AUTH_TYPE).get());
                fauth$logType(new UserProfile(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(NAME).get()), channel.attr(AUTH_TYPE).get());
                event.getUser().sendPacket(success_packet);
            }

        }
        final OptionalInt requestedCompressionThreshold = !connection.isMemoryConnection() && compressionThreshold >= 0 ? OptionalInt.of(compressionThreshold) : OptionalInt.empty();
        if (event.getPacketType() == PacketType.Login.Client.OPTIONS_APPLIED) {
            event.setCancelled(true);
            byte options = (byte) 1;
            if (ConnectionOptionsPacket.isEncryption(options)) {
                SessionKeys sessionKeys = Objects.requireNonNull(channel.attr(PENDING_KEYS).get(), "Key not initialized");
                channel.attr(PENDING_KEYS).set(null);
                SecretKey inboundKey = sessionKeys.inboundStreamKey(SessionKeyExchange.DEFAULT_SERVER_SIDE);
                SecretKey outboundKey = sessionKeys.outboundStreamKey(SessionKeyExchange.DEFAULT_SERVER_SIDE);
                StreamCryptoUtils.IVPair ivs = Objects.requireNonNull(channel.attr(PENDING_IV_KEYS).get(), "IVPair not initialized");
                try {
                    connection.setEncryptionKey(inboundKey, ivs.clientToServer(), outboundKey, ivs.serverToClient());
                    channel.eventLoop().execute(() -> {
                        var pipeline = channel.pipeline();
                        LOGGER.info("Encryption handlers: decrypt={}, encrypt={}",
                                pipeline.get("decrypt"), pipeline.get("encrypt"));
                    });


                } catch (CryptException e) {
                    throw new IllegalStateException("Protocol error", e);
                }
            }

            if (ConnectionOptionsPacket.isCompression(options)) {
                if (requestedCompressionThreshold.isEmpty()) {
                    throw new IllegalStateException("Compression options not initialized");
                }

                connection.setupCompression(requestedCompressionThreshold.getAsInt(), true);
            }
            event.getUser().sendPacket(channel.attr(INITIAL_SUCCESS).get());
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        Channel channel = (Channel) event.getUser().getChannel();
        Connection connection = channel.pipeline().get(Connection.class);
        if (event.getPacketType() == PacketType.Login.Server.LOGIN_SUCCESS) {
            WrapperLoginServerLoginSuccess packet = new WrapperLoginServerLoginSuccess(event);
            channel.attr(INITIAL_SUCCESS).set(packet);
            UserProfile profile = packet.getUserProfile();
            UUID uuid = profile.getUUID();
            if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
                FloodgateApi floodgate = FloodgateApi.getInstance();
                if (floodgate.isFloodgatePlayer(uuid)) {
                    channel.attr(AUTH_TYPE).set(LoginType.ClientType.BEDROCK);
                    fauth$logType(profile, channel.attr(AUTH_TYPE).get());
                    return;
                }
            }
            if (!channel.attr(VERIFIED).get()) {
                event.setCancelled(true);
                SessionKeyExchange sessionKeyExchange;
                int protocolVersion = SharedConstants.getCurrentVersion().protocolVersion();
                if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.PREMIUM) {
                    SessionKeyExchange.ServerSideFactory infoFactory = server.connectionPeerFactory();
                    sessionKeyExchange = infoFactory.createServerSide(connection.channelId(), "server", protocolVersion, true);
                    channel.attr(KEY_EXCHANGE).set(sessionKeyExchange);
                    WrapperLoginServerEncryptionRequest encryption_packet = new WrapperLoginServerEncryptionRequest(sessionKeyExchange.commonInfo().salt(), "server", sessionKeyExchange.publicKey(), true);
                    event.getUser().sendPacket(encryption_packet);
                } else if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.OFFLINE) {
                    SessionKeyExchange.ServerSideFactory infoFactory = server.connectionPeerFactory();
                    sessionKeyExchange = infoFactory.createServerSide(connection.channelId(), "server", protocolVersion, false);
                    channel.attr(KEY_EXCHANGE).set(sessionKeyExchange);
                    WrapperLoginServerEncryptionRequest encryption_packet = new WrapperLoginServerEncryptionRequest(sessionKeyExchange.commonInfo().salt(), "server", sessionKeyExchange.publicKey(), false);
                    event.getUser().sendPacket(encryption_packet);
                }

                channel.attr(VERIFIED).set(true);
                fauth$logType(profile, channel.attr(AUTH_TYPE).get());
            }


        }
    }
}