package com.dewitt.cassidyphotosorter;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Full-screen look at one photo (downsampled to at most 2048px so a
 * huge camera file can't blow up memory), with its facts and a
 * move-to-trash button that still goes through Android's dialog.
 */
public class PhotoViewActivity extends Activity {

    static final String EXTRA_ID = "photo_id";
    private static final int REQ_TRASH = 71;

    private Library.Photo photo;
    private Set<Long> pendingTrashIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        photo = Library.byId(getIntent().getLongExtra(EXTRA_ID, -1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 16),
                Ui.dp(this, 16), Ui.dp(this, 12));

        ImageView image = new ImageView(this);
        image.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(0xFF000000);
        root.addView(image);

        TextView info = Ui.body(this, "");
        info.setPadding(0, Ui.dp(this, 12), 0, 0);
        root.addView(info);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, Ui.dp(this, 10), 0, 0);
        Button back = Ui.secondary(this, "← Back");
        back.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        back.setOnClickListener(v -> finish());
        buttons.addView(back);
        Button trash = Ui.primary(this, "🗑  Move to trash");
        LinearLayout.LayoutParams trashLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f);
        trashLp.leftMargin = Ui.dp(this, 8);
        trash.setLayoutParams(trashLp);
        trash.setOnClickListener(v -> {
            if (photo == null) return;
            pendingTrashIds = new HashSet<>(Collections.singleton(photo.id));
            Library.requestTrash(this,
                    Collections.singletonList(photo), REQ_TRASH);
        });
        buttons.addView(trash);
        root.addView(buttons);

        setContentView(root);
        Ui.applyInsets(this);

        if (photo == null) {
            info.setText("This photo is no longer in the library "
                    + "(it may already be in the trash).");
            trash.setEnabled(false);
            return;
        }
        image.setContentDescription(photo.name);
        info.setText(photo.name + "\n"
                + Fmt.day(photo.dateMs()) + " · " + Fmt.size(photo.size)
                + (photo.width > 0
                        ? " · " + photo.width + "×" + photo.height : "")
                + "\n" + (photo.relPath.isEmpty()
                        ? photo.bucket : photo.relPath));
        loadFull(image);
    }

    private void loadFull(ImageView image) {
        final Library.Photo p = photo;
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver()
                        .openInputStream(p.uri())) {
                    BitmapFactory.decodeStream(in, null, bounds);
                }
                int sample = 1;
                int longest = Math.max(bounds.outWidth, bounds.outHeight);
                while (longest / (sample * 2) >= 1024) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                try (InputStream in = getContentResolver()
                        .openInputStream(p.uri())) {
                    bmp = BitmapFactory.decodeStream(in, null, opts);
                }
            } catch (Exception ignored) {
                // Fall through to the thumbnail below.
            }
            if (bmp == null) {
                try {
                    bmp = getContentResolver().loadThumbnail(p.uri(),
                            new android.util.Size(1024, 1024), null);
                } catch (Exception ignored) {
                }
            }
            final Bitmap result = bmp;
            runOnUiThread(() -> {
                if (result != null && !isFinishing()) {
                    image.setImageBitmap(result);
                }
            });
        }, "photo-full").start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_TRASH) return;
        if (resultCode == RESULT_OK) {
            Library.removeIds(pendingTrashIds);
            Ui.toast(this, "Moved to trash — recoverable for 30 days.");
            finish();
        } else {
            Ui.toast(this, "Nothing was moved.");
        }
        pendingTrashIds = new HashSet<>();
    }
}
