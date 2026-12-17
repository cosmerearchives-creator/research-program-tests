package com.cosmerearchives.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(16, 27, 27);
    private static final int SURFACE = Color.rgb(31, 48, 46);
    private static final int TEXT = Color.rgb(239, 246, 237);
    private static final int MUTED = Color.rgb(180, 200, 187);
    private static final int ACCENT = Color.rgb(201, 244, 148);

    private record AppEntry(ComponentName component, String name, ResolveInfo info) {}

    private final List<AppEntry> apps = new ArrayList<>();
    private final BroadcastReceiver packageChanges = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    && intent.getData() != null
                    && dockPackages.remove(intent.getData().getSchemeSpecificPart())) {
                preferences.edit().putStringSet(DOCK_PACKAGES, new HashSet<>(dockPackages)).apply();
            }
            reloadApps();
        }
    };
    private EditText search;
    private TextView empty;
    private Button setHome;
    private static final String HIDDEN_PACKAGES = "hidden_packages";
    private static final String DOCK_PACKAGES = "dock_packages";
    private SharedPreferences preferences;
    private Set<String> hiddenPackages;
    private Set<String> dockPackages;
    private LinearLayout home;
    private LinearLayout drawer;
    private LinearLayout dock;
    private Button hiddenToggle;
    private GridView grid;
    private boolean showingHidden;
    private ArrayAdapter<AppEntry> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {Color.rgb(45, 74, 66), BACKGROUND, Color.rgb(23, 39, 44)}));
        root.setFocusableInTouchMode(true);
        root.setPadding(dp(24), dp(16), dp(24), 0);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left + dp(24), safe.top + dp(16),
                        safe.right + dp(24), safe.bottom);
                return insets;
            });
        }

        preferences = getSharedPreferences("launcher", MODE_PRIVATE);
        hiddenPackages = new HashSet<>(preferences.getStringSet(HIDDEN_PACKAGES, Collections.emptySet()));
        dockPackages = new HashSet<>(preferences.getStringSet(DOCK_PACKAGES, Collections.emptySet()));
        home = createHome();
        root.addView(home, new LinearLayout.LayoutParams(-1, -1));

        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setFocusableInTouchMode(true);
        drawer.setBackgroundColor(BACKGROUND);
        root.addView(drawer, new LinearLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = action(R.string.home, () -> showHome());
        header.addView(back, new LinearLayout.LayoutParams(-2, dp(48)));
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        hiddenToggle = action(R.string.hidden_apps, () -> {
            showingHidden = !showingHidden;
            resetSearch();
            filterApps();
        });
        header.addView(hiddenToggle, new LinearLayout.LayoutParams(-2, dp(48)));
        drawer.addView(header);

        search = new EditText(this);
        search.setSingleLine();
        search.setId(View.generateViewId());
        search.setHint(R.string.search_apps);
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        search.setTextSize(16);
        search.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable searchBackground = new GradientDrawable();
        searchBackground.setColor(SURFACE);
        searchBackground.setCornerRadius(dp(16));
        search.setBackground(searchBackground);
        LinearLayout.LayoutParams searchLayout = new LinearLayout.LayoutParams(-1, dp(48));
        searchLayout.bottomMargin = dp(12);
        drawer.addView(search, searchLayout);

        android.widget.FrameLayout content = new android.widget.FrameLayout(this);
        drawer.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(88));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(dp(8));
        content.addView(grid, new android.widget.FrameLayout.LayoutParams(-1, -1));
        empty = label("", 16, MUTED);
        empty.setGravity(Gravity.CENTER);
        content.addView(empty, new android.widget.FrameLayout.LayoutParams(-1, -1));
        grid.setEmptyView(empty);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                AppTile tile = convertView instanceof AppTile ? (AppTile) convertView : new AppTile();
                tile.bind(getItem(position));
                return tile;
            }
        };
        grid.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterApps();
                grid.setSelection(0);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        setContentView(root);
        showHome();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::showHome);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(packageChanges, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(packageChanges, filter);
        }
    }

    @Override
    protected void onStop() {
        unregisterReceiver(packageChanges);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reloadApps();
        ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        boolean isHome = home != null && getPackageName().equals(home.activityInfo.packageName);
        setHome.setVisibility(isHome ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            showHome();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        showHome();
    }

    private LinearLayout createHome() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setFocusableInTouchMode(true);
        screen.setPadding(dp(8), dp(20), dp(8), dp(12));

        TextClock clock = new TextClock(this);
        clock.setTextSize(56);
        clock.setTextColor(TEXT);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        screen.addView(clock);

        TextClock date = new TextClock(this);
        String dateFormat = android.text.format.DateFormat.getBestDateTimePattern(
                Locale.getDefault(), "EEE MMM d");
        date.setFormat12Hour(dateFormat);
        date.setFormat24Hour(dateFormat);
        date.setTextSize(16);
        date.setTextColor(MUTED);
        screen.addView(date);

        setHome = action(R.string.set_default, this::requestHome);
        screen.addView(setHome, new LinearLayout.LayoutParams(-2, dp(48)));
        screen.addView(action(R.string.app_updates, this::openUpdates),
                new LinearLayout.LayoutParams(-2, dp(48)));
        screen.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER);
        screen.addView(dock, new LinearLayout.LayoutParams(-1, -2));

        Button allApps = action(R.string.all_apps, () -> {
            showingHidden = false;
            home.setVisibility(View.GONE);
            drawer.setVisibility(View.VISIBLE);
            drawer.requestFocus();
            filterApps();
        });
        allApps.setTextColor(BACKGROUND);
        allApps.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams buttonLayout = new LinearLayout.LayoutParams(-2, dp(52));
        buttonLayout.gravity = Gravity.CENTER_HORIZONTAL;
        screen.addView(allApps, buttonLayout);
        return screen;
    }

    private Button action(int text, Runnable onClick) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(TEXT);
        button.setOnClickListener(view -> onClick.run());
        return button;
    }

    private void showHome() {
        resetSearch();
        drawer.setVisibility(View.GONE);
        home.setVisibility(View.VISIBLE);
        home.requestFocus();
    }

    private void updateDock() {
        dock.removeAllViews();
        Set<String> displayed = new HashSet<>();
        for (AppEntry app : apps) {
            String packageName = app.component().getPackageName();
            if (dockPackages.contains(packageName) && !hiddenPackages.contains(packageName)
                    && displayed.add(packageName)) {
                AppShortcut shortcut = new AppShortcut();
                shortcut.bind(app, true);
                dock.addView(shortcut, new LinearLayout.LayoutParams(0, -2, 1));
            }
        }
    }

    private void offerDockChange(AppEntry app) {
        String packageName = app.component().getPackageName();
        if (hiddenPackages.contains(packageName)) {
            return;
        }
        boolean pinned = dockPackages.contains(packageName);
        if (!pinned && dockPackages.size() >= 4) {
            Toast.makeText(this, R.string.dock_full, Toast.LENGTH_SHORT).show();
            return;
        }
        int action = pinned ? R.string.unpin_home : R.string.pin_home;
        new AlertDialog.Builder(this)
                .setTitle(app.name())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(action, (dialog, which) -> {
                    if (pinned) {
                        dockPackages.remove(packageName);
                    } else {
                        dockPackages.add(packageName);
                    }
                    preferences.edit().putStringSet(DOCK_PACKAGES, new HashSet<>(dockPackages)).apply();
                    updateDock();
                }).show();
    }

    private void toggleHidden(AppEntry app) {
        String packageName = app.component().getPackageName();
        SharedPreferences.Editor editor = preferences.edit();
        if (!hiddenPackages.remove(packageName)) {
            hiddenPackages.add(packageName);
            if (dockPackages.remove(packageName)) {
                editor.putStringSet(DOCK_PACKAGES, new HashSet<>(dockPackages));
            }
        }
        editor.putStringSet(HIDDEN_PACKAGES, new HashSet<>(hiddenPackages)).apply();
        filterApps();
        updateDock();
    }

    private void reloadApps() {
        Intent launchable = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager packages = getPackageManager();
        apps.clear();
        for (ResolveInfo info : packages.queryIntentActivities(launchable, 0)) {
            String packageName = info.activityInfo.packageName;
            if (!getPackageName().equals(packageName)) {
                ComponentName component = new ComponentName(packageName, info.activityInfo.name);
                apps.add(new AppEntry(component, info.loadLabel(packages).toString(), info));
            }
        }
        Collator collator = Collator.getInstance();
        apps.sort((left, right) -> collator.compare(left.name(), right.name()));
        filterApps();
        updateDock();
    }

    private void filterApps() {
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        hiddenToggle.setText(showingHidden ? R.string.all_apps : R.string.hidden_apps);
        empty.setText(query.isEmpty()
                ? (showingHidden ? R.string.no_hidden_apps : R.string.no_apps)
                : R.string.no_matches);
        adapter.setNotifyOnChange(false);
        adapter.clear();
        for (AppEntry app : apps) {
            if (hiddenPackages.contains(app.component().getPackageName()) == showingHidden
                    && app.name().toLowerCase(Locale.ROOT).contains(query)) {
                adapter.add(app);
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void openApp(AppEntry app) {
        try {
            startActivity(Intent.makeMainActivity(app.component()));
            showHome();
        } catch (ActivityNotFoundException | SecurityException exception) {
            Toast.makeText(this, R.string.app_unavailable, Toast.LENGTH_SHORT).show();
            reloadApps();
        }
    }

    private void resetSearch() {
        if (search.hasFocus()) {
            getSystemService(InputMethodManager.class)
                    .hideSoftInputFromWindow(search.getWindowToken(), 0);
        }
        search.setText("");
        ((View) search.getParent()).requestFocus();
        grid.setSelection(0);
    }

    private void openUpdates() {
        Uri releases = Uri.parse("https://github.com/cosmerearchives-creator/research-program-tests/releases/latest");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, releases).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, R.string.update_browser_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation") // The Home role request presents a system activity.
    private void requestHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager roles = getSystemService(RoleManager.class);
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)
                        && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1);
                    return;
                }
            }
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException exception) {
            Toast.makeText(this, R.string.home_settings_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private TextView label(String text, int size, int color) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setGravity(Gravity.CENTER_VERTICAL);
        return label;
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private class AppShortcut extends LinearLayout {
        private final ImageView icon;
        private final TextView name;

        AppShortcut() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setPadding(dp(4), dp(8), dp(4), dp(4));
            setMinimumHeight(dp(76));
            android.util.TypedValue selectable = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true);
            setBackgroundResource(selectable.resourceId);
            icon = new ImageView(MainActivity.this);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
            name = label("", 13, TEXT);
            name.setGravity(Gravity.CENTER);
            name.setLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            addView(name, new LinearLayout.LayoutParams(-1, -2));
        }

        void bind(AppEntry app, boolean launchable) {
            icon.setImageDrawable(app.info().loadIcon(getPackageManager()));
            name.setText(app.name());
            setContentDescription(launchable ? app.name() : null);
            setOnClickListener(launchable ? view -> openApp(app) : null);
            setOnLongClickListener(launchable ? view -> {
                offerDockChange(app);
                return true;
            } : null);
            setClickable(launchable);
            setLongClickable(launchable);
        }
    }

    private class AppTile extends LinearLayout {
        private final AppShortcut shortcut;
        private final Button visibility;

        AppTile() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            shortcut = new AppShortcut();
            addView(shortcut, new LinearLayout.LayoutParams(-1, -2));
            visibility = new Button(MainActivity.this, null, android.R.attr.borderlessButtonStyle);
            visibility.setAllCaps(false);
            visibility.setTextColor(MUTED);
            addView(visibility, new LinearLayout.LayoutParams(-1, dp(48)));
        }

        void bind(AppEntry app) {
            shortcut.bind(app, !showingHidden);
            visibility.setText(showingHidden ? R.string.show_app : R.string.hide_app);
            visibility.setOnClickListener(view -> toggleHidden(app));
            visibility.setContentDescription(getString(
                    showingHidden ? R.string.show_named_app : R.string.hide_named_app, app.name()));
        }
    }
}
