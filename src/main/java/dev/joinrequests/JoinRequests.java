package dev.joinrequests;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserWhiteListEntry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

@Mod("joinrequests")
public final class JoinRequests {
    public static final ResourceLocation WAIT = ResourceLocation.fromNamespaceAndPath("joinrequests", "wait");
    public static final int QUERY = 0x4a5251;
    private static final int PAGE = 8;

    public JoinRequests() {
        MinecraftForge.EVENT_BUS.addListener(this::register);
        MinecraftForge.EVENT_BUS.addListener(this::remind);
    }

    public static boolean enabled(MinecraftServer server) {
        return Policy.enabled(server.isDedicatedServer(), server.usesAuthentication(),
                server.getPlayerList().isUsingWhitelist());
    }

    public static boolean eligible(MinecraftServer server, GameProfile profile, boolean banned, String key) {
        return Policy.canRequest(enabled(server), server.getPlayerList().isWhiteListed(profile), banned, key);
    }

    public static MutableComponent text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("joinrequests." + key, fallback, args);
    }

    private static RequestQueue queue(PlayerList players) throws IOException {
        return new RequestQueue(players.getWhiteList().getFile().toPath().resolveSibling("join-requests.json"),
                System.currentTimeMillis());
    }

    public static boolean pending(PlayerList players, UUID id) throws IOException {
        return queue(players).pending(id);
    }

    /** Null means the client can stay on the waiting screen. */
    public static Component apply(PlayerList players, GameProfile profile) {
        try {
            switch (queue(players).submit(profile.getId(), profile.getName())) {
                case NEW -> {
                    for (ServerPlayer player : players.getPlayers()) {
                        if (player.hasPermissions(3)) notify(player, text("new", "New join request from %s.", profile.getName()));
                    }
                }
                case FULL -> { return text("full", "Queue full. Please try again later."); }
                case REJECTED -> { return text("denied", "Request declined. Reconnect to submit a new request."); }
                case PENDING -> {}
            }
            return null;
        } catch (IOException e) {
            return failure();
        }
    }

    public static MutableComponent failure() {
        return text("failure", "Storage error. Check the request list and whitelist before retrying.");
    }

    private static void notify(ServerPlayer player, MutableComponent message) {
        player.sendSystemMessage(message.append(" ").append(button("list", "[Requests]", "list", false)));
    }

    private void remind(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.hasPermissions(3)
                || !enabled(player.server)) return;
        try {
            int count = profiles(player.server.getPlayerList(), false).size();
            if (count > 0) notify(player, text("count", "%s pending request(s).", count));
        } catch (IOException e) {
            player.sendSystemMessage(failure());
        }
    }

    private static boolean admin(CommandSourceStack source) {
        return source.hasPermission(3) && (source.getEntity() == null ||
                source.getEntity() instanceof ServerPlayer player && player.hasPermissions(3));
    }

    private void register(RegisterCommandsEvent event) {
        var root = literal("joinrequests").requires(JoinRequests::admin)
                .executes(ctx -> show(ctx.getSource(), false, 1));
        for (String action : List.of("list", "members")) {
            boolean members = action.equals("members");
            root.then(literal(action).executes(ctx -> show(ctx.getSource(), members, 1))
                    .then(argument("page", IntegerArgumentType.integer(1, 1000000))
                            .executes(ctx -> show(ctx.getSource(), members, IntegerArgumentType.getInteger(ctx, "page")))));
        }
        for (String action : List.of("approve", "reject", "remove")) {
            root.then(literal(action).then(argument("uuid", UuidArgument.uuid())
                    .executes(ctx -> decide(ctx.getSource(), action, UuidArgument.getUuid(ctx, "uuid")))));
        }
        event.getDispatcher().register(root);
    }

    private static MutableComponent button(String key, String label, String command, boolean confirm) {
        var action = confirm ? ClickEvent.Action.SUGGEST_COMMAND : ClickEvent.Action.RUN_COMMAND;
        return text(key, label).withStyle(style -> style.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent(action, "/joinrequests " + command)));
    }

    private static List<GameProfile> profiles(PlayerList players, boolean members) throws IOException {
        var result = new ArrayList<GameProfile>();
        if (!members) {
            queue(players).pending().forEach((id, entry) -> {
                var profile = new GameProfile(id, entry.name());
                if (!players.isWhiteListed(profile)) result.add(profile);
            });
            return result;
        }
        var whitelist = players.getWhiteList();
        var path = whitelist.getFile().toPath();
        if (Files.notExists(path)) return result;
        try (var reader = Files.newBufferedReader(path)) {
            for (var item : JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = item.getAsJsonObject();
                if (!row.has("name") || !row.has("uuid")) throw new IOException("Invalid whitelist");
                UUID id = UUID.fromString(row.get("uuid").getAsString());
                String name = row.get("name").getAsString();
                if (!RequestQueue.valid(id, name)) throw new IOException("Invalid member");
                var profile = new GameProfile(id, name);
                if (whitelist.isWhiteListed(profile)) result.add(profile);
            }
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException ex) {
            throw new IOException("Invalid whitelist", ex);
        }
        result.sort(Comparator.comparing(GameProfile::getName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static int fail(CommandSourceStack source, Component reason) {
        source.sendFailure(reason);
        return 0;
    }

    private static Component disabled() {
        return text("disabled", "Requires an online-mode dedicated server with whitelist enabled and operator level 3.");
    }

    private static int show(CommandSourceStack source, boolean members, int page) {
        if (!admin(source) || !enabled(source.getServer())) return fail(source, disabled());
        var players = source.getServer().getPlayerList();
        try {
            var rows = profiles(players, members);
            int start = (page - 1) * PAGE;
            var header = button("list", "[Requests]", "list", false).append(" ")
                    .append(button("members", "[Members]", "members", false))
                    .append(" " + page + "/" + Math.max(1, (rows.size() + PAGE - 1) / PAGE));
            String command = members ? "members " : "list ";
            if (page > 1) header.append(" ").append(button("back", "[Back]", command + (page - 1), false));
            if (start + PAGE < rows.size()) header.append(" ").append(button("next", "[Next]", command + (page + 1), false));
            source.sendSuccess(() -> header, false);
            if (start >= rows.size()) source.sendSuccess(() -> text("empty", "No entries."), false);
            for (int i = start; i < Math.min(start + PAGE, rows.size()); i++) {
                var profile = rows.get(i);
                String id = profile.getId().toString();
                var row = Component.literal(profile.getName() + " ");
                if (source.getEntity() == null) row.append(id + " ");
                if (members) {
                    if (players.isOp(profile)) row.append("[OP]");
                    else row.append(button("remove", "[Remove]", "remove " + id, true));
                } else {
                    row.append(button("approve", "[Approve]", "approve " + id, true)).append(" ")
                            .append(button("reject", "[Reject]", "reject " + id, true));
                }
                source.sendSuccess(() -> row, false);
            }
            return 1;
        } catch (IOException e) {
            return fail(source, failure());
        }
    }

    private static int decide(CommandSourceStack source, String action, UUID id) {
        boolean operator = admin(source);
        if (!operator || !enabled(source.getServer())) return fail(source, disabled());
        var players = source.getServer().getPlayerList();
        var whitelist = players.getWhiteList();
        var stale = text("stale", "Not eligible. Refresh the list.");
        try {
            var requests = queue(players);
            if (action.equals("remove")) {
                var profile = profiles(players, true).stream().filter(p -> id.equals(p.getId())).findFirst().orElse(null);
                if (profile == null || !Policy.canRemove(operator, whitelist.isWhiteListed(profile), players.isOp(profile)))
                    return fail(source, stale);
                whitelist.remove(profile);
                var online = players.getPlayer(id);
                if (online != null) online.connection.disconnect(text("removed", "Whitelist access removed."));
                whitelist.save();
                requests.remove(id);
            } else {
                var entry = requests.pending().get(id);
                if (entry == null) return fail(source, stale);
                var profile = new GameProfile(id, entry.name());
                if (!Policy.canDecide(operator, requests.pending(id), players.isWhiteListed(profile),
                        action.equals("approve") && players.getBans().isBanned(profile))) return fail(source, stale);
                if (action.equals("approve")) {
                    whitelist.add(new UserWhiteListEntry(profile));
                    try {
                        whitelist.save();
                    } catch (IOException failure) {
                        whitelist.remove(profile);
                        throw failure;
                    }
                    requests.remove(id);
                } else if (!requests.reject(id)) return fail(source, stale);
            }
            source.sendSuccess(() -> text("saved", "Decision saved."), false);
            return 1;
        } catch (IOException e) {
            return fail(source, failure());
        }
    }
}
