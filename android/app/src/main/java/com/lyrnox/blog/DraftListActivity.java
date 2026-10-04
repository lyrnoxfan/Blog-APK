package com.lyrnox.blog;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toolbar;

import com.lyrnox.blog.db.ArticleDb;
import com.lyrnox.blog.sync.SyncManager;
import com.lyrnox.blog.util.Frontmatter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 本地文章列表：离线可写，有网自动同步。 */
public class DraftListActivity extends Activity {

    private ArticleDb db;
    private List<ArticleDb.Row> rows;
    private ArticleAdapter adapter;
    private TextView syncStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_draft_list);
        db = new ArticleDb(this);

        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle("✍️ 写文章");
        toolbar.setNavigationIcon(android.R.drawable.ic_menu_revert);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.draft_list_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_new) {
                startActivity(new Intent(this, EditorActivity.class));
                return true;
            } else if (id == R.id.action_sync) {
                doSync();
                return true;
            }
            return false;
        });

        syncStatus = findViewById(R.id.sync_status);
        ListView listView = findViewById(R.id.list);
        adapter = new ArticleAdapter();
        listView.setAdapter(adapter);
        listView.setEmptyView(findViewById(R.id.empty));
        listView.setOnItemClickListener((parent, view, position, id) -> {
            Intent i = new Intent(this, EditorActivity.class);
            i.putExtra("slug", rows.get(position).slug);
            startActivity(i);
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            ArticleDb.Row row = rows.get(position);
            new AlertDialog.Builder(this)
                    .setTitle("删除文章")
                    .setMessage("删除「" + displayTitle(row) + "」？\n有网时会自动同步到服务器。")
                    .setPositiveButton("删除", (d, w) -> {
                        db.markDeleted(row.slug);
                        refresh();
                        doSync();
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        doSync();
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    private void refresh() {
        rows = db.getAll();
        adapter.notifyDataSetChanged();
        long dirty = 0;
        for (ArticleDb.Row r : rows) if (r.dirty) dirty++;
        syncStatus.setText(dirty > 0 ? "● " + dirty + " 篇待上传" : "✓ 全部已同步");
        syncStatus.setTextColor(dirty > 0 ? 0xFFF59E0B : 0xFF16A34A);
    }

    private void doSync() {
        syncStatus.setText("⟳ 同步中…");
        syncStatus.setTextColor(0xFF5B8DEF);
        SyncManager.syncNow(this, result -> {
            refresh();
            Toast.makeText(this, result.message +
                    (result.pushed > 0 ? "（上传 " + result.pushed + "）" : ""), Toast.LENGTH_SHORT).show();
        });
    }

    private static String displayTitle(ArticleDb.Row row) {
        String t = Frontmatter.getTitle(Frontmatter.parse(row.content));
        return t.isEmpty() ? row.slug : t;
    }

    private class ArticleAdapter extends BaseAdapter {
        private final SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

        @Override public int getCount() { return rows == null ? 0 : rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = getLayoutInflater().inflate(R.layout.item_article, parent, false);
            }
            ArticleDb.Row row = rows.get(position);
            TextView title = v.findViewById(R.id.item_title);
            TextView meta = v.findViewById(R.id.item_meta);
            TextView badge = v.findViewById(R.id.item_badge);
            title.setText(displayTitle(row));
            meta.setText(row.slug + "  ·  " + fmt.format(new Date(row.updatedAt)));
            if (row.deleted) {
                badge.setText("待删除");
                badge.setTextColor(0xFFEF4444);
            } else if (row.dirty) {
                badge.setText("待上传");
                badge.setTextColor(0xFFF59E0B);
            } else {
                badge.setText("已同步");
                badge.setTextColor(0xFF16A34A);
            }
            return v;
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) { return false; }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) { return false; }
}
