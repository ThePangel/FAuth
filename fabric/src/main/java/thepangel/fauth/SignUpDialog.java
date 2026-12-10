package thepangel.fauth;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.Dialog;

public class SignUpDialog {
    private static final String REGISTER_JSON = """
                    {
                      "type": "minecraft:multi_action",
                      "title": "Register",
                      "body": {
                        "type": "minecraft:plain_message",
                        "contents": "Please enter a code and set a password"
                      },
                      "inputs": [
                        {
                          "type": "minecraft:text",
                          "key": "Code",
                          "width": 50,
                          "label": "Code",
                          "label_visible": true,
                          "max_length": 5
                        },
                        {
                          "type": "minecraft:text",
                          "key": "Password",
                          "label": "Password",
                          "label_visible": true,
                          "max_length": 16
                        }
                      ],
                      "can_close_with_escape": false,
                      "after_action": "close",
                      "pause": false,
                      "actions": [
                        {
                          "label": "Register and Join",
                          "action": {
                            "type": "minecraft:dynamic/custom",
                            "id": "fauth:register"
                          }
                        },
                        {
                          "label": "Exit",
                          "action": {
                            "type": "minecraft:dynamic/custom",
                            "id": "fauth:kick"
                          }
                        }
                      ]
                    }
            """;

    static ClientboundShowDialogPacket signUpPacket(MinecraftServer server) {
        JsonElement json = JsonParser.parseString(REGISTER_JSON);
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Dialog dialog = Dialog.DIRECT_CODEC.parse(ops, json).getOrThrow();
        return new ClientboundShowDialogPacket(Holder.direct(dialog));
    }
}
