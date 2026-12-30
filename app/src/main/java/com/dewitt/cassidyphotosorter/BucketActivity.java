package com.dewitt.cassidyphotosorter;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * One pile (or one month) as a thumbnail grid. Tap views a photo;
 * long-press (or the Select button) starts picking, then "Move to
 * trash" hands the chosen photos to Android's own trash dialog.
 */
public class BucketActivity extends Activity {

    static final String EXTRA_KEY = "bucket_key";
    static final String EXTRA_TITLE = "bucket_title";
    private static final int REQ_TRASH = 51;

    private String key;
    private String titleText;
    private List<Library.Photo> photos = new ArrayList<>();
    private final Set<Long> selected = new HashSet<>();
    private boolean selecting = false;
    private Set<Long> pendingTrashIds = new HashSet<>();

    private TextView header;
    private Button selectButton;
    private LinearLayout bottomBar;
    private TextView bottomLabel;
    private GridAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        key = getIntent().getStringExtra(EXTRA_KEY);
        titleText = getIntent().getStringExtra(EXTRA_TITLE);
        if (titleText == null) titleText = "Photos";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 16),
                Ui.dp(this, 16), Ui.dp(this, 12));

        header = Ui.title(this, titleText);
        header.setTextSize(21);
        root.addView(header);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        selectButton = Ui.secondary(this, "☑  Select");
        selectButton.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        selectButton.setOnClickListener(v -> {
            if (selecting) {
                // In selection mode this button selects everything shown.
                for (Library.Photo p : photos) selected.add(p.id);
                refresh();
            } else {
                selecting = true;
                refresh();
            }
        });
        actions.addView(selectButton);
        Button back = Ui.secondary(this, "← Back");
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        backLp.leftMargin = Ui.dp(this, 8);
        back.setLayoutParams(backLp);
        back.setOnClickListener(v -> finish());
        actions.addView(back);
        root.addView(actions);

        GridView grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(Ui.dp(this, 6));
        grid.setVerticalSpacing(Ui.dp(this, 6));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        adapter = new GridAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            Library.Photo p = photos.get(position);
            if (selecting) {
                toggle(p);
            } else {
                Intent intent = new Intent(this, PhotoViewActivity.class);
                intent.putExtra(PhotoViewActivity.EXTRA_ID, p.id);
                startActivity(intent);
            }
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            selecting = true;
            toggle(photos.get(position));
            return true;
        });
        root.addView(grid);

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(0, Ui.dp(this, 10), 0, 0);
        bottomLabel = Ui.body(this, "");
        bottomBar.addView(bottomLabel);
        LinearLayout bottomButtons = new LinearLayout(this);
        bottomButtons.setOrientation(LinearLayout.HORIZONTAL);
        bottomButtons.setPadding(0, Ui.dp(this, 6), 0, 0);
        Button trash = Ui.primary(this, "🗑  Move to trash");
        trash.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));
        trash.setOnClickListener(v -> confirmTrash());
        bottomButtons.addView(trash);
        Button cancel = Ui.secondary(this, "Cancel");
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cancelLp.leftMargin = Ui.dp(this, 8);
        cancel.setLayoutParams(cancelLp);
        cancel.setOnClickListener(v -> {
            selecting = false;
            selected.clear();
            refresh();
        });
        bottomButtons.addView(cancel);
        bottomBar.addView(bottomButtons);
        root.addView(bottomBar);

        setContentView(root);
        Ui.applyInsets(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        photos = new ArrayList<>(Library.bucket(key));
        // Drop selections that no longer exist (e.g. trashed in viewer).
        Set<Long> alive = Library.idsOf(photos);
        selected.retainAll(alive);
        refresh();
    }

    private void toggle(Library.Photo p) {
        if (!selected.remove(p.id)) selected.add(p.id);
        refresh();
    }

    private void refresh() {
        header.setText(titleText + "\n"
                + Fmt.countSize(photos.size(), Library.bytesOf(photos)));
        header.setTextSize(19);
        selectButton.setText(selecting ? "Select all shown" : "☑  Select");
        bottomBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (selecting) {
            long bytes = 0;
            for (Library.Photo p : photos) {
                if (selected.contains(p.id)) bytes += Math.max(0, p.size);
            }
            bottomLabel.setText(selected.isEmpty()
                    ? "Tap photos to pick them. Nothing moves until "
                            + "Android asks you to confirm."
                    : Fmt.countSize(selected.size(), bytes) + " picked");
        }
        adapter.notifyDataSetChanged();
    }

    private void confirmTrash() {
        if (selected.isEmpty()) {
            Ui.toast(this, "Pick at least one photo first.");
            return;
        }
        List<Library.Photo> chosen = new ArrayList<>();
        for (Library.Photo p : photos) {
            if (selected.contains(p.id)) chosen.add(p);
        }
        pendingTrashIds = Library.idsOf(chosen);
        Library.requestTrash(this, chosen, REQ_TRASH);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_TRASH) return;
        if (resultCode == RESULT_OK) {
            int n = pendingTrashIds.size();
            Library.removeIds(pendingTrashIds);
            selected.clear();
            selecting = false;
            photos = new ArrayList<>(Library.bucket(key));
            refresh();
            Ui.toast(this, Fmt.photos(n) + " moved to trash — "
                    + "recoverable for 30 days.");
        } else {
            Ui.toast(this, "Nothing was moved.");
        }
        pendingTrashIds = new HashSet<>();
    }

    private final class GridAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return photos.size();
        }

        @Override
        public Object getItem(int position) {
            return photos.get(position);
        }

        @Override
        public long getItemId(int position) {
            return photos.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            FrameLayout cell;
            ImageView img;
            CheckBox check;
            TextView label;
            if (convertView instanceof FrameLayout) {
                cell = (FrameLayout) convertView;
                img = (ImageView) cell.getChildAt(0);
                check = (CheckBox) cell.getChildAt(1);
                label = (TextView) cell.getChildAt(2);
            } else {
                cell = new FrameLayout(BucketActivity.this);
                int h = Ui.dp(BucketActivity.this, 112);
                cell.setLayoutParams(new GridView.LayoutParams(
                        GridView.LayoutParams.MATCH_PARENT, h));
                cell.setBackgroundColor(0xFF16222F);
                img = new ImageView(BucketActivity.this);
                img.setLayoutParams(new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                cell.addView(img);
                check = new CheckBox(BucketActivity.this);
                FrameLayout.LayoutParams checkLp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
                checkLp.gravity = Gravity.TOP | Gravity.END;
                check.setLayoutParams(checkLp);
                check.setClickable(false);
                check.setFocusable(false);
                check.setBackgroundColor(0xAA0D1520);
                cell.addView(check);
                label = new TextView(BucketActivity.this);
                label.setTextColor(0xFFFFFFFF);
                label.setTextSize(11);
                label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setBackgroundColor(0xAA000000);
                label.setPadding(Ui.dp(BucketActivity.this, 5),
                        Ui.dp(BucketActivity.this, 1),
                        Ui.dp(BucketActivity.this, 5),
                        Ui.dp(BucketActivity.this, 1));
                FrameLayout.LayoutParams labelLp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
                labelLp.gravity = Gravity.BOTTOM | Gravity.START;
                label.setLayoutParams(labelLp);
                cell.addView(label);
            }
            Library.Photo p = photos.get(position);
            img.setContentDescription(p.name + ", " + Fmt.day(p.dateMs()));
            Thumbs.load(BucketActivity.this, img, p, 256);
            check.setVisibility(selecting ? View.VISIBLE : View.GONE);
            check.setChecked(selected.contains(p.id));
            label.setText(Fmt.size(p.size));
            cell.setAlpha(selecting && !selected.contains(p.id) ? 0.55f : 1f);
            return cell;
        }
    }
}
