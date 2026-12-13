package thepangel.fauth.core;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public class DiscordHandler {
    static JDA api;

    public static void runBot(String token, int expire) {
        api = JDABuilder.createLight(token).addEventListeners(new codeCommand(expire)).build();

        api.upsertCommand(Commands.slash("code", "Gives you the auth code")).queue();


    }

    public static void shutdown() {
        if (api != null) {
            api.shutdown();
        }
    }

    public static class codeCommand extends ListenerAdapter {
        private final int expire;

        public codeCommand(int expire) {
            this.expire = expire;
        }

        @Override
        public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
            if (!event.getName().equals("code")) {
                return;
            }

            String code = String.valueOf(CodeHandler.generateCode(expire));
            event.deferReply(true).queue();
            event.getHook().sendMessage(code).queue();
        }
    }

}
