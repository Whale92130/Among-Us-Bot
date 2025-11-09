package org.jointheleague.features.whale;

import org.javacord.api.event.message.MessageCreateEvent;
import org.jointheleague.features.abstract_classes.Feature;
import org.jointheleague.features.help_embed.plain_old_java_objects.help_embed.HelpEmbed;
import org.javacord.api.entity.message.MessageBuilder;
import org.javacord.api.entity.message.component.ActionRow;
import org.javacord.api.entity.message.component.Button;

public class Schedule extends Feature {

    // Replace this with YOUR Discord user ID (enable Developer Mode → right-click yourself → Copy ID)
    private static final long OWNER_ID = 627731416502763541L;

    public Schedule(String channelName) {
        super(channelName);
        helpEmbed = new HelpEmbed(
                "Among Us Controls",
                "**Commands**\n"
              + "• `!amongus` Posts buttons to mute/unmute everyone\n"
              + "   in the busiest voice channel. On ties, it prefers the clicker’s channel."
        );
    }

    @Override
    public void handle(MessageCreateEvent event) {
        if (event.getMessageAuthor().isBotUser()) return;

        String msg = event.getMessageContent().trim().toLowerCase();

        // --- Hidden shutdown command (only for owner) ---
        if (msg.equals("!stop") && event.getMessageAuthor().getId() == OWNER_ID) {
            event.getChannel().sendMessage("🛑 Bot shutting down...");
            System.out.println("Bot stopped manually by owner " + OWNER_ID);
            System.exit(0); // ends the program
            return;
        }

        // --- Among Us button command ---
        if (!(msg.startsWith("!amogus") || msg.startsWith("!amongus") || msg.startsWith("!among us"))) {
            return;
        }

        new MessageBuilder()
                .setContent("🔊 Voice controls (targets busiest voice channel; on ties uses the clicker’s VC)")
                .addComponents(
                        ActionRow.of(
                                Button.danger("amg:muteall", "Mute All"),
                                Button.success("amg:unmuteall", "Unmute All")
                        )
                )
                .send(event.getChannel());
    }
}
