package com.lyrnox.blog;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toolbar;

import com.lyrnox.blog.db.ArticleDb;
import com.lyrnox.blog.sync.SyncManager;
import com.lyrnox.blog.util.Frontmatter;

/** 原生 Markdown 编辑器：离线保存到本地，有网自动上传。 */
public class EditorActivity extends Activity {

    private ArticleDb db;
    private String slug;          // null = 新文章
    private Frontmatter.Parsed original;
    private boolean wasDraft;

    private EditText slugInput;
    private EditText titleInput;
    private EditText descInput;
    private CheckBox draftCheck;
    private EditText bodyInput;
    private TextView wordCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor);
        db = new ArticleDb(this);

        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(android.R.drawable.ic_menu_revert);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.editor_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_save) {
                save();
                return true;
            }
            return false;
        });

        slugInput = findViewById(R.id.input_slug);
        titleInput = findViewById(R.id.input_title);
        descInput = findViewById(R.id.input_desc);
        draftCheck = findViewById(R.id.check_draft);
        bodyInput = findViewById(R.id.input_body);
        wordCount = findViewById(R.id.word_count);

        slug = getIntent().getStringExtra("slug");
        if (slug != null) {
            toolbar.setTitle("编辑文章");
            ArticleDb.Row row = db.get(slug);
            if (row == null) {
                Toast.makeText(this, "文章不存在", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            original = Frontmatter.parse(row.content);
            wasDraft = Frontmatter.getDraft(original);
            slugInput.setText(slug);
            slugInput.setEnabled(false);
            titleInput.setText(Frontmatter.getTitle(original));
            descInput.setText(Frontmatter.getDescription(original));
            draftCheck.setChecked(wasDraft);
            bodyInput.setText(original.body);
        } else {
            toolbar.setTitle("新文章");
            original = Frontmatter.parse("");
            wasDraft = true;
            draftCheck.setChecked(true);
            slugInput.setHint("留空自动生成");
        }

        updateCount();
        bodyInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { updateCount(); }
        });
    }

    private void updateCount() {
        wordCount.setText("约 " + Frontmatter.countWords(bodyInput.getText().toString()) + " 字");
    }

    private void save() {
        String title = titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            Toast.makeText(this, "标题不能为空", Toast.LENGTH_SHORT).show();
            return;
        }
        String finalSlug = slug;
        if (finalSlug == null) {
            String input = slugInput.getText().toString().trim();
            finalSlug = input.isEmpty() ? Frontmatter.slugify(title) : input;
            if (!finalSlug.matches("[\\p{L}\\p{N}._-]+")) {
                Toast.makeText(this, "slug 只能含字母、数字、中文、._-", Toast.LENGTH_SHORT).show();
                return;
            }
            // 避免与本地/已同步的 slug 重复
            String base = finalSlug;
            int n = 2;
            while (db.exists(finalSlug)) {
                finalSlug = base + "-" + (n++);
            }
        }
        String content = Frontmatter.build(
                original,
                title,
                descInput.getText().toString().trim(),
                draftCheck.isChecked(),
                bodyInput.getText().toString(),
                slug == null,
                wasDraft);
        db.saveLocal(finalSlug, content);
        Toast.makeText(this, "已保存到本地" +
                (SyncManager.isOnline(this) ? "，正在上传…" : "（离线，联网后自动上传）"),
                Toast.LENGTH_SHORT).show();
        SyncManager.syncNow(this, null);
        finish();
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }
}
