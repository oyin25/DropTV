package dev.droptv;

import android.app.Activity;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Saved TVs, then the apps installed on the connected one. */
final class ManagePanel {
    interface Host {
        TransferService service();
        void connectTo(String endpoint);
    }

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.]+");

    private final Activity screen;
    private final Host host;
    private final TextView title;
    private final ArrayAdapter<String> adapter;
    private final List<Runnable> actions = new ArrayList<>();
    private String state = "";
    private boolean apps;

    ManagePanel(Activity screen, LinearLayout box, Host host) {
        this.screen = screen;
        this.host = host;
        title = new TextView(screen);
        title.setTextSize(22);
        title.setTextColor(screen.getColor(R.color.ink));
        int pad = Ui.dp(screen, 20);
        title.setPadding(pad, pad, pad, pad / 2);
        ListView list = new ListView(screen);
        adapter = new ArrayAdapter<String>(screen, android.R.layout.simple_list_item_1) {
            @Override public android.view.View getView(int i, android.view.View old,
                    android.view.ViewGroup parent) {
                TextView t = (TextView) super.getView(i, old, parent);
                t.setTextColor(screen.getColor(R.color.ink));
                t.setTextSize(15);
                return t;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> actions.get(i).run());
        box.addView(title);
        box.addView(list, -1, -1);
    }

    void refresh(boolean force) {
        TransferService s = host.service();
        String now = s == null ? "" : s.address + s.connected() + s.busy();
        if (!force && now.equals(state)) return;
        state = now;
        if (apps && s != null && s.connected()) return;
        showTvs();
    }

    private void row(String text, Runnable action) {
        actions.add(action);
        adapter.add(text);
    }

    private void clear(String heading) {
        title.setText(heading);
        actions.clear();
        adapter.clear();
    }

    private void showTvs() {
        apps = false;
        clear("Your TVs");
        TransferService s = host.service();
        for (String[] tv : TvStore.targets(screen)) {
            boolean on = s != null && s.connected() && tv[1].equals(s.address);
            row(tv[0] + "\n" + tv[1] + (on ? "  •  Connected" : "  •  Tap to connect"), () -> {
                if (on) showApps();
                else host.connectTo(tv[1]);
            });
        }
        if (actions.isEmpty()) row("No saved TVs yet. Connect one from Home.", () -> {});
    }

    private void shell(String command, Consumer<String> done) {
        TransferService s = host.service();
        if (s != null) s.run(command, done);
    }

    private void showApps() {
        apps = true;
        clear("Loading apps…");
        shell("pm list packages -3", out -> {
            if (!apps) return;
            clear("Apps on this TV");
            row("‹  Back to TVs", this::showTvs);
            List<String> names = new ArrayList<>();
            for (String line : out.split("\\r?\\n")) {
                if (line.startsWith("package:")) names.add(line.substring(8).trim());
            }
            java.util.Collections.sort(names);
            for (String name : names) {
                if (NAME.matcher(name).matches()) row(name, () -> options(name));
            }
            if (names.isEmpty()) row(out.trim().isEmpty() ? "No installed apps." : out.trim(), () -> {});
        });
    }

    private void options(String app) {
        String[] items = {"Open on TV", "Grant permissions", "Accessibility on / off", "Uninstall"};
        Dialogs.show(Dialogs.prompt(screen, app, null).setItems(items, (d, i) -> {
            if (i == 0) open(app);
            else if (i == 1) grant(app);
            else if (i == 2) accessibility(app);
            else Dialogs.show(Dialogs.prompt(screen, "Uninstall?", app)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton("Uninstall", (x, y) -> shell("pm uninstall " + app, out -> {
                        Dialogs.notice(screen, "Uninstall", out.trim());
                        if (apps) showApps();
                    })));
        }).setNegativeButton(R.string.cancel, null));
    }

    private void grant(String app) {
        shell("dumpsys package " + app, out -> {
            Matcher m = Pattern.compile("(android\\.permission\\.[A-Z0-9_]+): granted=false").matcher(out);
            StringBuilder command = new StringBuilder();
            while (m.find()) command.append("pm grant " + app + " " + m.group(1) + "; ");
            if (command.length() == 0) {
                Dialogs.notice(screen, "Permissions", "No runtime permissions waiting to be granted.");
                return;
            }
            shell(command.toString(), result -> Dialogs.notice(screen, "Permissions",
                    result.trim().isEmpty() ? "Granted." : result.trim()));
        });
    }

    private void open(String app) {
        // TV apps usually declare the Leanback launcher; phone-style apps only the normal one.
        String start = "monkey -p " + app + " -c android.intent.category.";
        shell(start + "LEANBACK_LAUNCHER 1 || " + start + "LAUNCHER 1", out -> {
            if (!out.contains("Events injected: 1")) {
                Dialogs.notice(screen, "Open on TV", "The TV could not open this app.");
            }
        });
    }

    private static final String ENABLED = "settings get secure enabled_accessibility_services";

    private void accessibility(String app) {
        shell("cmd package query-services --brief -a android.accessibilityservice.AccessibilityService",
                out -> {
            Matcher m = Pattern.compile("(?m)^\\s*(" + Pattern.quote(app) + "/[A-Za-z0-9_.$]+)\\s*$")
                    .matcher(out);
            if (!m.find()) {
                Dialogs.notice(screen, "Accessibility", "No accessibility service found for this app.");
                return;
            }
            String service = m.group(1);
            shell(ENABLED, current -> {
                String old = current.trim().equals("null") ? "" : current.trim();
                if (!old.matches("[A-Za-z0-9_.$/:]*")) {
                    Dialogs.notice(screen, "Accessibility", old);
                    return;
                }
                boolean on = enabled(old, app);
                Dialogs.show(Dialogs.prompt(screen, "Accessibility", app)
                        .setMessage(on ? "Currently on." : "Currently off.")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(on ? "Turn off" : "Turn on",
                                (d, w) -> setAccessibility(app, service, old, !on)));
            });
        });
    }

    private static boolean enabled(String list, String app) {
        for (String entry : list.split(":")) {
            if (entry.startsWith(app + "/")) return true;
        }
        return false;
    }

    private void setAccessibility(String app, String service, String old, boolean on) {
        StringBuilder value = new StringBuilder();
        for (String entry : old.split(":")) {
            if (!entry.isEmpty() && !entry.startsWith(app + "/")) value.append(entry).append(':');
        }
        if (on) value.append(service).append(':');
        String command;
        if (value.length() == 0) {
            command = "settings delete secure enabled_accessibility_services";
        } else {
            value.setLength(value.length() - 1);
            command = "settings put secure enabled_accessibility_services '" + value + "'";
        }
        if (on) command += " && settings put secure accessibility_enabled 1";
        // Read the setting back, so the message reports what the TV actually stored.
        shell(command, result -> shell(ENABLED, now -> Dialogs.notice(screen, "Accessibility",
                enabled(now.trim(), app) == on ? (on ? "Turned on." : "Turned off.")
                        : "The TV did not accept the change. " + result.trim())));
    }
}
