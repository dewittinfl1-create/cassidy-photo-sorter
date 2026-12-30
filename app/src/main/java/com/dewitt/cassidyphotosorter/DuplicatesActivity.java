package com.dewitt.cassidyphotosorter;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Possible-duplicate groups (same file size + same dimensions — a
 * strong hint, shown honestly as "possible"). Each group card lists
 * its copies with checkboxes; "Keep oldest, pick the rest" does the
 * marking, and Android's own trash dialog still confirms everything.
 */
public class DuplicatesActivity extends Activity {

    private static final int REQ_TRASH = 61;
    private static final int MAX_GROUPS_SHOWN = 100;

    private LinearLayout listRoot;
    private TextView bottomLabel;
    private final Set<Long> selected = new HashSet<>();
    private Set<Long> pendingTrashIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 16),
                Ui.dp(this, 16), Ui.dp(this, 12));

        TextView title = Ui.title(this, "👯 Possible duplicates");
        title.setTextSize(21);
        root.addView(title);
        root.addView(Ui.body(this,
                "\nThese photos match in file size and dimensions, so "
                        + "they are very likely copies of each other. "
                        + "Look before you pick — you are the judge."));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        Button keepOldestAll = Ui.secondary(this,
                "Keep oldest in every group");
        keepOldestAll.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));
        keepOldestAll.setOnClickListener(v -> {
            selected.clear();
            for (List<Library.Photo> group : Library.dupGroups) {
                for (int i = 1; i < group.size(); i++) {
                    selected.add(group.get(i).id);
                }
            }
            rebuild();
        });
        actions.addView(keepOldestAll);
        Button back = Ui.secondary(this, "← Back");
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        backLp.leftMargin = Ui.dp(this, 8);
        back.setLayoutParams(backLp);
        back.setOnClickListener(v -> finish());
        actions.addView(back);
        root.addView(actions);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        listRoot = new LinearLayout(this);
        listRoot.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listRoot);
        root.addView(scroll);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(0, Ui.dp(this, 10), 0, 0);
        bottomLabel = Ui.body(this, "");
        bottom.addView(bottomLabel);
        LinearLayout bottomButtons = new LinearLayout(this);
        bottomButtons.setOrientation(LinearLayout.HORIZONTAL);
        bottomButtons.setPadding(0, Ui.dp(this, 6), 0, 0);
        Button trash = Ui.primary(this, "🗑  Move picked to trash");
        trash.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));
        trash.setOnClickListener(v -> confirmTrash());
        bottomButtons.addView(trash);
        Button clear = Ui.secondary(this, "Clear picks");
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clearLp.leftMargin = Ui.dp(this, 8);
        clear.setLayoutParams(clearLp);
        clear.setOnClickListener(v -> {
            selected.clear();
            rebuild();
        });
        bottomButtons.addView(clear);
        bottom.addView(bottomButtons);
        root.addView(bottom);

        setContentView(root);
        Ui.applyInsets(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    private void rebuild() {
        listRoot.removeAllViews();
        if (Library.dupGroups.isEmpty()) {
            listRoot.addView(Ui.body(this,
                    "\nNo possible duplicates left. Tidy library!"));
        }
        int shown = Math.min(MAX_GROUPS_SHOWN, Library.dupGroups.size());
        for (int g = 0; g < shown; g++) {
            listRoot.addView(groupCard(Library.dupGroups.get(g)));
        }
        if (Library.dupGroups.size() > shown) {
            listRoot.addView(Ui.body(this,
                    "\nShowing the " + shown + " biggest groups of "
                            + Library.dupGroups.size() + ". Clean these "
                            + "up and the rest will surface."));
        }
        updateBottom();
    }

    private LinearLayout groupCard(List<Library.Photo> group) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_panel);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(cardLp);

        Library.Photo first = group.get(0);
        TextView head = new TextView(this);
        head.setText(group.size() + " copies · " + Fmt.size(first.size)
                + " each · " + first.width + "×" + first.height);
        head.setTextColor(Ui.TEXT);
        head.setTextSize(15);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(head);

        for (int i = 0; i < group.size(); i++) {
            card.addView(copyRow(group.get(i), i == 0));
        }

        Button keep = Ui.secondary(this, "Keep oldest, pick the rest");
        keep.setLayoutParams(Ui.matchWrap(this, 8));
        keep.setOnClickListener(v -> {
            for (int i = 1; i < group.size(); i++) {
                selected.add(group.get(i).id);
            }
            selected.remove(group.get(0).id);
            rebuild();
        });
        card.addView(keep);
        return card;
    }

    private LinearLayout copyRow(Library.Photo p, boolean oldest) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 8), 0, 0);

        ImageView thumb = new ImageView(this);
        int s = Ui.dp(this, 64);
        thumb.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackgroundColor(0xFF0D1520);
        thumb.setContentDescription(p.name);
        Thumbs.load(this, thumb, p, 192);
        thumb.setOnClickListener(v -> {
            Intent intent = new Intent(this, PhotoViewActivity.class);
            intent.putExtra(PhotoViewActivity.EXTRA_ID, p.id);
            startActivity(intent);
        });
        row.addView(thumb);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textsLp.leftMargin = Ui.dp(this, 10);
        texts.setLayoutParams(textsLp);
        TextView name = new TextView(this);
        name.setText(p.name + (oldest ? "  (oldest)" : ""));
        name.setTextColor(Ui.TEXT);
        name.setTextSize(14);
        texts.addView(name);
        TextView detail = new TextView(this);
        detail.setText(Fmt.day(p.dateMs()) + " · "
                + (p.relPath.isEmpty() ? p.bucket : p.relPath));
        detail.setTextColor(Ui.MUTED);
        detail.setTextSize(12);
        texts.addView(detail);
        row.addView(texts);

        CheckBox check = new CheckBox(this);
        check.setChecked(selected.contains(p.id));
        check.setOnCheckedChangeListener((button, isChecked) -> {
            if (isChecked) selected.add(p.id);
            else selected.remove(p.id);
            updateBottom();
        });
        row.addView(check);
        return row;
    }

    private void updateBottom() {
        long bytes = 0;
        for (Long id : selected) {
            Library.Photo p = Library.byId(id);
            if (p != null) bytes += Math.max(0, p.size);
        }
        bottomLabel.setText(selected.isEmpty()
                ? "Nothing picked yet. Android will ask you to confirm "
                        + "before anything moves to the trash."
                : Fmt.countSize(selected.size(), bytes)
                        + " picked for the trash");
    }

    private void confirmTrash() {
        if (selected.isEmpty()) {
            Ui.toast(this, "Pick at least one copy first.");
            return;
        }
        List<Library.Photo> chosen = new ArrayList<>();
        for (Long id : selected) {
            Library.Photo p = Library.byId(id);
            if (p != null) chosen.add(p);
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
            rebuild();
            Ui.toast(this, Fmt.photos(n) + " moved to trash — "
                    + "recoverable for 30 days.");
        } else {
            Ui.toast(this, "Nothing was moved.");
        }
        pendingTrashIds = new HashSet<>();
    }
}
