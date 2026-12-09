package de.philw.textgenerator.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.philw.textgenerator.TextGenerator;
import de.philw.textgenerator.manager.MessagesManager;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Asynchronous Modrinth update checker for https://modrinth.com/plugin/textgenerator.
 * Checks on startup and every 12 hours without blocking the server thread, logs a clean console
 * notice once per discovered release, and sends a clickable download link to server owners/OPs on join.
 */
public final class ModrinthUpdateChecker implements Listener {

    public static final String MODRINTH_SLUG = "textgenerator";
    public static final String MODRINTH_PAGE_URL = "https://modrinth.com/plugin/" + MODRINTH_SLUG;
    private static final String MODRINTH_API_URL = "https://api.modrinth.com/v2/project/" + MODRINTH_SLUG + "/version";
    private static final String UPDATE_PERMISSION = "textgenerator.update";
    private static final long CHECK_INTERVAL_TICKS = 20L * 60L * 60L * 12L; // 12 hours
    private static final long JOIN_NOTIFY_DELAY_TICKS = 40L; // 2 seconds after join

    private final TextGenerator plugin;
    private final String currentVersion;
    private final HttpClient httpClient;
    private final Set<UUID> notifiedPlayers = ConcurrentHashMap.newKeySet();

    private volatile ReleaseInfo latestAvailableRelease;
    private volatile String lastLoggedVersion;
    private BukkitTask periodicTask;

    public ModrinthUpdateChecker(TextGenerator plugin) {
        this.plugin = plugin;
        this.currentVersion = plugin.getDescription().getVersion();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public void start() {
        stop();
        periodicTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin,
                this::checkForUpdates,
                20L,
                CHECK_INTERVAL_TICKS
        );
    }

    public void stop() {
        if (periodicTask != null) {
            periodicTask.cancel();
            periodicTask = null;
        }
        notifiedPlayers.clear();
    }

    private void checkForUpdates() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(MODRINTH_API_URL))
                    .timeout(Duration.ofSeconds(5))
                    .header("User-Agent", "DidlDimpfe/TextGenerator/" + currentVersion + " (" + MODRINTH_PAGE_URL + ")")
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body() == null || response.body().isBlank()) {
                plugin.getLogger().fine("Modrinth update check returned HTTP " + response.statusCode());
                return;
            }

            ReleaseInfo latest = parseLatestRelease(response.body());
            if (latest == null) {
                return;
            }

            if (isNewerVersion(latest.versionNumber(), currentVersion)) {
                ReleaseInfo previous = latestAvailableRelease;
                latestAvailableRelease = latest;
                if (previous == null || !latest.versionNumber().equals(previous.versionNumber())) {
                    notifiedPlayers.clear();
                }
                if (!latest.versionNumber().equals(lastLoggedVersion)) {
                    lastLoggedVersion = latest.versionNumber();
                    plugin.getLogger().info("A new version of TextGenerator is available: v"
                            + latest.versionNumber() + " (current: v" + currentVersion + ")");
                    plugin.getLogger().info("Download on Modrinth: " + latest.downloadUrl());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Could not check Modrinth for updates: " + e.getMessage());
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        ReleaseInfo release = latestAvailableRelease;
        if (release == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isOp() && !player.hasPermission(UPDATE_PERMISSION)) {
            return;
        }
        if (!notifiedPlayers.add(player.getUniqueId())) {
            return;
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                notifiedPlayers.remove(player.getUniqueId());
                return;
            }
            sendUpdateNotice(player, release);
        }, JOIN_NOTIFY_DELAY_TICKS);
    }

    private void sendUpdateNotice(Player player, ReleaseInfo release) {
        TextComponent message = new TextComponent(MessagesManager.getMessage(
                "updateAvailable",
                release.versionNumber(),
                currentVersion
        ));

        TextComponent link = new TextComponent(ChatColor.GREEN + "" + ChatColor.UNDERLINE + "[Modrinth]");
        link.setHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_TEXT,
                new Text(ChatColor.YELLOW + "Click to open " + release.downloadUrl())
        ));
        link.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, release.downloadUrl()));

        message.addExtra(" ");
        message.addExtra(link);
        player.spigot().sendMessage(message);
    }

    /**
     * Parses a Modrinth /v2/project/{slug}/version JSON array and returns the highest listed release.
     */
    public static ReleaseInfo parseLatestRelease(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        JsonElement root = JsonParser.parseString(jsonBody);
        if (!root.isJsonArray()) {
            return null;
        }
        JsonArray versions = root.getAsJsonArray();
        ReleaseInfo best = null;
        for (JsonElement element : versions) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject obj = element.getAsJsonObject();
            String versionType = getString(obj, "version_type");
            if (versionType != null && !versionType.equalsIgnoreCase("release")) {
                continue;
            }
            String status = getString(obj, "status");
            if (status != null && !status.equalsIgnoreCase("listed")) {
                continue;
            }
            String versionNumber = getString(obj, "version_number");
            if (versionNumber == null || versionNumber.isBlank()) {
                continue;
            }
            String id = getString(obj, "id");
            String downloadUrl = (id != null && !id.isBlank())
                    ? MODRINTH_PAGE_URL + "/version/" + id
                    : MODRINTH_PAGE_URL + "/versions";

            if (best == null || isNewerVersion(versionNumber, best.versionNumber())) {
                best = new ReleaseInfo(versionNumber, downloadUrl);
            }
        }
        return best;
    }

    /**
     * Returns true if candidate is strictly newer than current using numeric semantic version comparison.
     * Examples: 2.0.1 > 2.0.0, 2.1.0 > 2.0.9, 1.0.10 > 1.0.6, 2.0.0 > 2.0.0-SNAPSHOT.
     */
    public static boolean isNewerVersion(String candidate, String current) {
        if (candidate == null || current == null) {
            return false;
        }
        ParsedVersion a = ParsedVersion.parse(candidate);
        ParsedVersion b = ParsedVersion.parse(current);
        if (a == null || b == null) {
            return false;
        }
        int maxLen = Math.max(a.parts.length, b.parts.length);
        for (int i = 0; i < maxLen; i++) {
            int va = i < a.parts.length ? a.parts[i] : 0;
            int vb = i < b.parts.length ? b.parts[i] : 0;
            if (va != vb) {
                return va > vb;
            }
        }
        // Stable release (e.g. 2.0.0) is newer than a pre-release of the same number (e.g. 2.0.0-SNAPSHOT)
        return !a.preRelease && b.preRelease;
    }

    private static String getString(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el != null && el.isJsonPrimitive()) ? el.getAsString() : null;
    }

    public ReleaseInfo getLatestAvailableRelease() {
        return latestAvailableRelease;
    }

    public record ReleaseInfo(String versionNumber, String downloadUrl) {
    }

    private record ParsedVersion(int[] parts, boolean preRelease) {
        static ParsedVersion parse(String raw) {
            String trimmed = raw.trim();
            if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
                trimmed = trimmed.substring(1);
            }
            if (trimmed.isEmpty()) {
                return null;
            }
            int dashIdx = trimmed.indexOf('-');
            boolean pre = dashIdx >= 0;
            String core = pre ? trimmed.substring(0, dashIdx) : trimmed;
            int plusIdx = core.indexOf('+');
            if (plusIdx >= 0) {
                core = core.substring(0, plusIdx);
            }
            String[] tokens = core.split("\\.");
            int[] nums = new int[tokens.length];
            for (int i = 0; i < tokens.length; i++) {
                String digits = tokens[i].replaceAll("[^0-9]", "");
                if (digits.isEmpty()) {
                    return null;
                }
                try {
                    nums[i] = Integer.parseInt(digits);
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            return new ParsedVersion(nums, pre);
        }
    }
}
