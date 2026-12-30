package com.dewitt.cassidyphotosorter;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Home dashboard: permission explanation first, then totals, buckets
 * (screenshots / camera / downloads & WhatsApp / biggest / possible
 * duplicates) and the month-by-month sorting view.
 */
public class MainActivity extends Activity {

    private static final int REQ_PERMISSION = 41;
    private LinearLayout root;
    private boolean scanning = false;
    private boolean askedOnce = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 20),
                Ui.dp(this, 20), Ui.dp(this, 28));
        scroll.addView(root);
        setContentView(scroll);
        Ui.applyInsets(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!hasPhotoAccess()) {
            showPermissionScreen();
        } else if (Library.scanned) {
            showDashboard();
        } else {
            startScan();
        }
    }

    // ---- permission -------------------------------------------------

    private boolean hasFullAccess() {
        if (Build.VERSION.SDK_INT >= 33) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasPartialAccess() {
        return Build.VERSION.SDK_INT >= 34
                && checkSelfPermission(
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasPhotoAccess() {
        return hasFullAccess() || hasPartialAccess();
    }

    private void showPermissionScreen() {
        root.removeAllViews();
        root.addView(Ui.title(this, "📷 Cassidy Photo Sorter"));
        TextView intro = Ui.body(this,
                "\nCassidy needs to see your photos to sort them.\n\n"
                        + "• Screenshots, camera photos, downloads and "
                        + "WhatsApp saves get their own piles.\n"
                        + "• Possible duplicates and your biggest files "
                        + "are easy to spot.\n"
                        + "• Photos are grouped month by month.\n\n"
                        + "Nothing leaves your phone. There is no internet "
                        + "in this app at all — no uploads, no account.\n\n"
                        + "Cleanup always asks first: anything you move "
                        + "goes to Android's trash through Android's own "
                        + "confirmation, and stays recoverable for 30 days. "
                        + "This app never deletes anything on its own.");
        root.addView(intro);
        Button allow = Ui.primary(this, "Allow photo access");
        allow.setLayoutParams(Ui.matchWrap(this, 24));
        allow.setOnClickListener(v -> requestAccess());
        root.addView(allow);
        if (askedOnce) {
            TextView hint = Ui.body(this,
                    "\nIf the permission box doesn't appear, Android is "
                            + "remembering a \"no\". You can turn it on in "
                            + "Settings → Apps → Cassidy Photo Sorter → "
                            + "Permissions → Photos and videos.");
            root.addView(hint);
        }
    }

    private void requestAccess() {
        askedOnce = true;
        List<String> perms = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 34) {
            perms.add(Manifest.permission.READ_MEDIA_IMAGES);
            perms.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        } else if (Build.VERSION.SDK_INT >= 33) {
            perms.add(Manifest.permission.READ_MEDIA_IMAGES);
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        requestPermissions(perms.toArray(new String[0]), REQ_PERMISSION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSION) {
            if (hasPhotoAccess()) {
                startScan();
            } else {
                showPermissionScreen();
                Ui.toast(this, "No problem — nothing was looked at. "
                        + "Tap Allow whenever you're ready.");
            }
        }
    }

    // ---- scanning ---------------------------------------------------

    private void startScan() {
        if (scanning) return;
        scanning = true;
        root.removeAllViews();
        root.addView(Ui.title(this, "📷 Cassidy Photo Sorter"));
        final TextView status = Ui.body(this, "\nLooking through your photos…");
        root.addView(status);
        new Thread(() -> {
            Library.scan(this, count -> runOnUiThread(() ->
                    status.setText("\nLooking through your photos… "
                            + count + " so far")));
            runOnUiThread(() -> {
                scanning = false;
                showDashboard();
            });
        }, "photo-scan").start();
    }

    // ---- dashboard --------------------------------------------------

    private void showDashboard() {
        Library.dirty = false;
        root.removeAllViews();
        root.addView(Ui.title(this, "📷 Cassidy Photo Sorter"));

        if (hasPartialAccess() && !hasFullAccess()) {
            TextView partial = Ui.body(this,
                    "\nYou allowed access to selected photos only, so this "
                            + "is sorting just those. For the full library, "
                            + "allow all photos in Settings → Apps → "
                            + "Cassidy Photo Sorter → Permissions.");
            partial.setTextColor(Ui.WARN);
            root.addView(partial);
        }

        TextView totals = Ui.body(this,
                "\n" + Fmt.photos(Library.all.size()) + " · "
                        + Fmt.size(Library.totalBytes) + " on this phone");
        totals.setTextSize(17);
        totals.setTextColor(Ui.TEXT);
        root.addView(totals);

        root.addView(Ui.heading(this, "Piles"));
        addBucketRow("🖼  Screenshots", Library.BUCKET_SCREENSHOTS,
                Library.screenshots);
        addBucketRow("📸  Camera photos", Library.BUCKET_CAMERA,
                Library.camera);
        addBucketRow("⬇  Downloads & WhatsApp saves",
                Library.BUCKET_DOWNLOADS, Library.downloads);
        addBucketRow("🐘  Biggest files", Library.BUCKET_BIGGEST,
                Library.biggest);

        LinearLayout dupRow = Ui.row(this, "👯  Possible duplicates",
                Library.dupGroups.isEmpty()
                        ? "None found — nice and tidy"
                        : Library.dupGroups.size() + " groups · "
                                + Library.dupExtraCount + " extra copies · "
                                + "about " + Fmt.size(Library.dupWastedBytes)
                                + " could be freed");
        dupRow.setOnClickListener(v -> {
            if (Library.dupGroups.isEmpty()) {
                Ui.toast(this, "No possible duplicates found.");
            } else {
                startActivity(new Intent(this, DuplicatesActivity.class));
            }
        });
        root.addView(dupRow);

        root.addView(Ui.heading(this, "By month"));
        if (Library.months.isEmpty()) {
            root.addView(Ui.body(this, "No photos found."));
        }
        for (Map.Entry<String, List<Library.Photo>> e
                : Library.months.entrySet()) {
            String label;
            if ("0000-00".equals(e.getKey())) {
                label = "Date unknown";
            } else {
                label = Fmt.monthLabel(e.getValue().get(0).dateMs());
            }
            LinearLayout row = Ui.row(this, label,
                    Fmt.countSize(e.getValue().size(),
                            Library.bytesOf(e.getValue())));
            final String key = "month:" + e.getKey();
            final String title = label;
            row.setOnClickListener(v -> openBucket(key, title));
            root.addView(row);
        }

        Button refresh = Ui.secondary(this, "↻  Look again (rescan)");
        refresh.setLayoutParams(Ui.matchWrap(this, 24));
        refresh.setOnClickListener(v -> startScan());
        root.addView(refresh);

        TextView guard = Ui.body(this,
                "\nHow cleanup works: you pick photos, Android itself "
                        + "asks you to confirm, and they move to the trash "
                        + "— recoverable for 30 days. This app never "
                        + "deletes on its own and nothing is uploaded "
                        + "anywhere.");
        root.addView(guard);
    }

    private void addBucketRow(String label, String key,
                              List<Library.Photo> photos) {
        LinearLayout row = Ui.row(this, label,
                Fmt.countSize(photos.size(), Library.bytesOf(photos)));
        row.setOnClickListener(v -> {
            if (photos.isEmpty()) {
                Ui.toast(this, "Nothing in this pile.");
            } else {
                openBucket(key, label);
            }
        });
        root.addView(row);
    }

    private void openBucket(String key, String title) {
        Intent intent = new Intent(this, BucketActivity.class);
        intent.putExtra(BucketActivity.EXTRA_KEY, key);
        intent.putExtra(BucketActivity.EXTRA_TITLE, title);
        startActivity(intent);
    }
}
