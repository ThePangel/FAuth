package thepangel.fauth;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

import java.util.List;

import static net.kyori.adventure.text.format.NamedTextColor.RED;

@SuppressWarnings("PatternValidation")
public class AuthDialogs {


    public static Dialog signUp(String error, String code, String password) {
       return Dialog.create(builder -> builder.empty()
               .base(DialogBase.builder(Component.text("Register")).canCloseWithEscape(false)
                       .body(List.of(
                                   DialogBody.plainMessage(error != null
                                           ? Component.text(error).color(RED)
                                           : Component.empty()),
                               DialogBody.plainMessage(Component.text("Please enter a code and set a password"))
                       ))
                       .inputs(List.of(
                               DialogInput.text("Code", 50, Component.text("Code"), true, code == null ? "" : code, 5, null
                               ),
                               DialogInput.text("Password", 206, Component.text("Password"), true, password == null ? "" : password, 24, null
                               )
                       ))
                       .build())
               .type(DialogType.multiAction(
                       List.of(

                               ActionButton.create(
                                       Component.text("Register and Join"),
                                       null, 150,
                                       DialogAction.customClick(
                                               Key.key("fauth:register"), null
                                       )
                               ),
                               ActionButton.create(
                                       Component.text("Exit"),
                                       null, 150,
                                       DialogAction.customClick(
                                               Key.key("fauth:kick"), null
                                       )
                               )
                       ),
                       null,
                       2
               ))
       );
    }

    public static Dialog signUpOnline(String error) {
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("Register")).canCloseWithEscape(false)
                        .body(List.of(
                                DialogBody.plainMessage(error != null
                                        ? Component.text(error).color(RED)
                                        : Component.empty()),
                                DialogBody.plainMessage(Component.text("Please enter a code"))
                        ))
                        .inputs(List.of(
                                DialogInput.text("Code", 50, Component.text("Code"), true, "", 5, null
                                )
                        ))
                        .build())
                .type(DialogType.multiAction(
                        List.of(

                                ActionButton.create(
                                        Component.text("Register and Join"),
                                        null, 150,
                                        DialogAction.customClick(
                                                Key.key("fauth:register"), null
                                        )
                                ),
                                ActionButton.create(
                                        Component.text("Exit"),
                                        null, 150,
                                        DialogAction.customClick(
                                                Key.key("fauth:kick"), null
                                        )
                                )
                        ),
                        null,
                        2
                ))
        );
    }

    public static Dialog logInPacket(String error) {
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("Log-In")).canCloseWithEscape(false)
                        .body(List.of(
                                DialogBody.plainMessage(error != null
                                        ? Component.text(error).color(RED)
                                        : Component.empty()),
                                DialogBody.plainMessage(Component.text("Please enter a password"))
                        ))
                        .inputs(List.of(
                                DialogInput.text("Password", 206, Component.text("Password"), true, "", 24, null
                                )
                        ))
                        .build())
                .type(DialogType.multiAction(
                        List.of(

                                ActionButton.create(
                                        Component.text("Register and Join"),
                                        null, 150,
                                        DialogAction.customClick(
                                                Key.key("fauth:register"), null
                                        )
                                ),
                                ActionButton.create(
                                        Component.text("Exit"),
                                        null, 150,
                                        DialogAction.customClick(
                                                Key.key("fauth:kick"), null
                                        )
                                )
                        ),
                        null,
                        2
                ))
        );
    }
}
