package thepangel.fauth;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.Dialog;

public class AuthDialogs {
    private static final String REGISTER_JSON = """
                    {
                      "type": "minecraft:multi_action",
                      "title": "Register",
                      "body": [
                        %ERROR%
                        {"type": "minecraft:plain_message",
                        "contents": "Please enter a code and set a password"}
                      ],
                      "inputs": [
                        {
                          "type": "minecraft:text",
                          "key": "Code",
                          "width": 50,
                          "label": "Code",
                          "label_visible": true,
                          "max_length": 5,
                          initial: %CODE%
                        },
                        {
                          "type": "minecraft:text",
                          "key": "Password",
                          "label": "Password",
                          "label_visible": true,
                          "max_length": 24,
                          initial: %PASSWORD%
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

    private final static String REGISTER_ONLINE_JSON = """
            {
              "type": "minecraft:multi_action",
              "title": "Register",
              "body": [
                %ERROR%
                {"type": "minecraft:plain_message",
                "contents": "Please enter a code"}
              ],
              "inputs": [
                {
                  "type": "minecraft:text",
                  "key": "Code",
                  "width": 50,
                  "label": "Code",
                  "label_visible": true,
                  "max_length": 5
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

    private final static String LOGIN_JSON = """
            {
              "type": "minecraft:multi_action",
              "title": "Log In",
              "body": [
                %ERROR%
                {"type": "minecraft:plain_message",
                "contents": "Enter password to Log In"}
              ],
              "inputs": [
                {
                  "type": "minecraft:text",
                  "key": "Password",
                  "label": "Password",
                  "label_visible": true,
                  "max_length": 24
                }
              ],
              "can_close_with_escape": false,
              "after_action": "close",
              "pause": false,
              "actions": [
                {
                  "label": "Log In",
                  "action": {
                    "type": "minecraft:dynamic/custom",
                    "id": "fauth:login"
                  }
                },
                {
                  "label": "Exit",
                  "action": {
                    "type": "minecraft:dynamic/custom",
                    "id": "fauth:kick",
                    "additions": {}
                  }
                }
              ]
            }
            """;

    public static ClientboundShowDialogPacket signUpPacket(MinecraftServer server, String error, String code, String password) {
        String errorBlock = error == null ? "" : """
                { "type": "minecraft:plain_message",
                  "contents": { "text": %s, "color": "red" } },
                """.formatted(new JsonPrimitive(error));
        String codeBlock = code == null
                ? "\"\""
                : new JsonPrimitive(code).toString();
        String passwordBlock = password == null
                ? "\"\""
                : new JsonPrimitive(password).toString();
        JsonElement json = JsonParser.parseString(REGISTER_JSON.replace("%ERROR%", errorBlock).replace("%CODE%", codeBlock).replace("%PASSWORD%", passwordBlock));
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Dialog dialog = Dialog.DIRECT_CODEC.parse(ops, json).getOrThrow();
        return new ClientboundShowDialogPacket(Holder.direct(dialog));
    }

    public static ClientboundShowDialogPacket signUpOnlinePacket(MinecraftServer server, String error) {
        String errorBlock = error == null ? "" : """
                { "type": "minecraft:plain_message",
                  "contents": { "text": %s, "color": "red" } },
                """.formatted(new JsonPrimitive(error));
        JsonElement json = JsonParser.parseString(REGISTER_ONLINE_JSON.replace("%ERROR%", errorBlock));
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Dialog dialog = Dialog.DIRECT_CODEC.parse(ops, json).getOrThrow();
        return new ClientboundShowDialogPacket(Holder.direct(dialog));
    }

    public static ClientboundShowDialogPacket logInPacket(MinecraftServer server, String error) {
        String errorBlock = error == null ? "" : """
                { "type": "minecraft:plain_message",
                  "contents": { "text": %s, "color": "red" } },
                """.formatted(new JsonPrimitive(error));
        JsonElement json = JsonParser.parseString(LOGIN_JSON.replace("%ERROR%", errorBlock));
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Dialog dialog = Dialog.DIRECT_CODEC.parse(ops, json).getOrThrow();
        return new ClientboundShowDialogPacket(Holder.direct(dialog));
    }
}
