package thepangel.fauth;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientEncryptionResponse;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientLoginStart;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerDisconnect;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerEncryptionRequest;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerLoginSuccess;
import com.google.common.primitives.Ints;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.services.ProfileResult;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.kyori.adventure.text.Component;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Crypt;
import net.minecraft.util.CryptException;
import net.minecraft.util.RandomSource;
import org.bukkit.Bukkit;
import org.geysermc.floodgate.api.FloodgateApi;
import thepangel.fauth.core.LoginType;

import javax.crypto.SecretKey;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.security.PrivateKey;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static thepangel.fauth.FAuth.LOGGER;

public class Listener implements PacketListener {
    public static final AttributeKey<LoginType.ClientType> AUTH_TYPE = AttributeKey.valueOf("fauth:auth_type");
    public static final AttributeKey<String> NAME = AttributeKey.valueOf("fauth:name");
    public static final AttributeKey<Boolean> VERIFIED = AttributeKey.valueOf("fauth:verified");
    public static final AttributeKey<byte[]> CHALLENGE = AttributeKey.valueOf("fauth:challenge");
    public static final AttributeKey<WrapperLoginServerLoginSuccess> INITIAL_SUCCESS = AttributeKey.valueOf("fauth:initial_success");
    public static ConcurrentHashMap<UUID, LoginType.ClientType> is_type = new ConcurrentHashMap<>();

    MinecraftServer server = MinecraftServer.getServer();

    private void fauth$logType(UserProfile profile, LoginType.ClientType type) {
        LOGGER.info("FAuth: Type is {}", type);
        LOGGER.info("UUID is {}", profile.getUUID());
    }

    public boolean isChallengeValid(final byte[] challenge_local, final byte[] packet_challenge) {
        return Arrays.equals(packet_challenge, challenge_local);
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

            final String digest;
            try {
                PrivateKey serverPrivateKey = this.server.getKeyPair().getPrivate();
                byte[] packet_challenge = Crypt.decryptUsingKey(
                        serverPrivateKey,
                        packet.getEncryptedVerifyToken()
                                .orElseThrow(() -> new IllegalStateException("Missing verify token"))
                );
                if (!this.isChallengeValid(channel.attr(CHALLENGE).get(), packet_challenge)) {
                    throw new IllegalStateException("Protocol error");
                }
                SecretKey secretKey = packet.getSecretKey(serverPrivateKey);
                digest = new BigInteger(Crypt.digestData("", this.server.getKeyPair().getPublic(), secretKey)).toString(16);
                connection.setEncryptionKey(secretKey);
            } catch (CryptException e) {
                throw new IllegalStateException("Protocol error", e);
            }
            SocketAddress remoteAddr = event.getAddress();

            if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.PREMIUM) {
                if (remoteAddr instanceof InetSocketAddress inet && inet.getAddress() != null) {
                    String name = Objects.requireNonNull(channel.attr(NAME).get(), "Player name not initialized");
                    try {
                        ProfileResult result = server.services().sessionService().hasJoinedServer(name, digest, inet.getAddress());
                        if (result != null) {
                            GameProfile profile = result.profile();
                            LOGGER.info("UUID of player {} is {}", profile.name(), profile.id());
                            is_type.put(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(AUTH_TYPE).get());
                            fauth$logType(new UserProfile(profile.id(), profile.name()), channel.attr(AUTH_TYPE).get());
                            event.getUser().sendPacket(channel.attr(INITIAL_SUCCESS).get());                        }
                    } catch (AuthenticationUnavailableException e) {
                        WrapperLoginServerDisconnect disconnect_packet = new WrapperLoginServerDisconnect(Component.translatable("Failed Mojang Verification"));
                        event.getUser().sendPacket(disconnect_packet);

                    }
                }
            } else if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.OFFLINE) {
                is_type.put(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(AUTH_TYPE).get());
                fauth$logType(new UserProfile(UUIDUtil.createOfflinePlayerUUID(channel.attr(NAME).get()), channel.attr(NAME).get()), channel.attr(AUTH_TYPE).get());
                event.getUser().sendPacket(channel.attr(INITIAL_SUCCESS).get());
            }


        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        Channel channel = (Channel) event.getUser().getChannel();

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
                channel.attr(CHALLENGE).set(Ints.toByteArray(RandomSource.create().nextInt()));
                if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.PREMIUM) {
                    WrapperLoginServerEncryptionRequest encryption_packet = new WrapperLoginServerEncryptionRequest("", server.getKeyPair().getPublic().getEncoded(), channel.attr(CHALLENGE).get(), true);
                    event.getUser().sendPacket(encryption_packet);
                } else if (channel.attr(AUTH_TYPE).get() == LoginType.ClientType.OFFLINE) {
                    WrapperLoginServerEncryptionRequest encryption_packet = new WrapperLoginServerEncryptionRequest("", server.getKeyPair().getPublic().getEncoded(), channel.attr(CHALLENGE).get(), false);
                    event.getUser().sendPacket(encryption_packet);
                }

                channel.attr(VERIFIED).set(true);
            }
        }
    }
}