package org.jointheleague.discord_bot;

import org.javacord.api.DiscordApi;
import org.javacord.api.DiscordApiBuilder;
import org.javacord.api.entity.channel.ServerVoiceChannel;
import org.javacord.api.entity.intent.Intent;
import org.javacord.api.entity.message.MessageFlag;
import org.javacord.api.entity.permission.PermissionType;
import org.javacord.api.entity.server.Server;
import org.javacord.api.entity.user.User;
import org.jointheleague.features.abstract_classes.Feature;
import org.jointheleague.features.help_embed.HelpListener;
import org.jointheleague.features.whale.Schedule;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class DiscordBot {

    private final String token;
    private final String channelName;

    DiscordApi api;
    HelpListener helpListener;

    public DiscordBot(String token, String channelName) {
        this.token = token;
        this.channelName = channelName;
        this.helpListener = new HelpListener(channelName);
    }

    public void connect(boolean printInvite) {

        api = new DiscordApiBuilder()
                .setToken(token)                         // RAW token (no "Bot " prefix)
                .setAllNonPrivilegedIntents()
                .addIntents(
                        Intent.MESSAGE_CONTENT,          // read commands like !amogus
                        Intent.GUILD_VOICE_STATES        // see who is in voice to mute/unmute
                )
                .login()
                .join();

        // --- Buttons: handle mute/unmute; resolve channel at click-time with tie-breaker ---
        api.addButtonClickListener(event -> {
            String id = event.getButtonInteraction().getCustomId();
            if (!id.startsWith("amg:")) return; // not our buttons

            Optional<Server> serverOpt = event.getButtonInteraction().getServer();
            if (serverOpt.isEmpty()) {
                event.getButtonInteraction().createImmediateResponder()
                        .setContent("❌ Not in a server.")
                        .setFlags(MessageFlag.EPHEMERAL)
                        .respond();
                return;
            }
            Server server = serverOpt.get();

            String[] parts = id.split(":", 2);
            if (parts.length < 2) {
                event.getButtonInteraction().createImmediateResponder()
                        .setContent("⚠️ Invalid button payload.")
                        .setFlags(MessageFlag.EPHEMERAL)
                        .respond();
                return;
            }
            String action = parts[1]; // "muteall" or "unmuteall"

            // Find busiest voice channels now
            List<ServerVoiceChannel> all = server.getVoiceChannels();
            int max = all.stream().mapToInt(vc -> vc.getConnectedUsers().size()).max().orElse(0);

            List<ServerVoiceChannel> candidates = all.stream()
                    .filter(vc -> vc.getConnectedUsers().size() == max && max > 0)
                    .collect(Collectors.toList());

            if (candidates.isEmpty()) {
                event.getButtonInteraction().createImmediateResponder()
                        .setContent("ℹ️ Nobody is in a voice channel right now.")
                        .setFlags(MessageFlag.EPHEMERAL)
                        .respond();
                return;
            }

            // Tie-breaker: the clicker's current voice channel if it's among the candidates
            User clicker = event.getButtonInteraction().getUser();
            Optional<ServerVoiceChannel> clickerVc = server.getConnectedVoiceChannel(clicker.getId());

            ServerVoiceChannel chosen;
            if (clickerVc.isPresent() && candidates.stream().anyMatch(vc -> vc.getId() == clickerVc.get().getId())) {
                chosen = clickerVc.get();
            } else {
                // Final fallback: alphabetically first by name
                chosen = candidates.stream()
                        .min(Comparator.comparing(vc -> vc.getName().toLowerCase()))
                        .get();
            }

            // Permission check: need MUTE_MEMBERS
            boolean canMute = server.hasPermission(api.getYourself(), PermissionType.MUTE_MEMBERS);
            if (!canMute) {
                event.getButtonInteraction().createImmediateResponder()
                        .setContent("❌ I need the **Mute Members** permission.")
                        .setFlags(MessageFlag.EPHEMERAL)
                        .respond();
                return;
            }

            int count = 0;
            for (User u : chosen.getConnectedUsers()) {
                if ("muteall".equals(action)) {
                    u.mute(server).exceptionally(t -> null);
                } else if ("unmuteall".equals(action)) {
                    u.unmute(server).exceptionally(t -> null);
                }
                count++;
            }

            String past = "muteall".equals(action) ? "🔇 Muted" : "🔈 Unmuted";

            // Ephemeral ack only (panel stays put)
            event.getButtonInteraction().createImmediateResponder()
                    .setContent(past + " " + count + " user(s) in **" + chosen.getName() + "**.")
                    .setFlags(MessageFlag.EPHEMERAL)
                    .respond();
        });

        if (printInvite) {
            System.out.println("To authorize your bot, send your teacher this link: "
                    + api.createBotInvite()
                    + "\n\tThis message can be disabled in org.jointheleague.Launcher.java");
        }

        // Announce connection
        api.getServerTextChannelsByName(channelName)
           .forEach(ch -> ch.sendMessage(api.getYourself().getName() + " has connected,\nDo !help for all commands"));

        // Help listener
        api.addMessageCreateListener(helpListener);

        // Feature that posts the buttons for the busiest voice channel
        addFeature(new Schedule(channelName));
    }

    private void addFeature(Feature feature){
        api.addMessageCreateListener(feature);
        helpListener.addHelpEmbed(feature.getHelpEmbed());
    }
}
