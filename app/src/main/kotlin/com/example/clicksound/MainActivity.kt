package com.example.clicksound

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {

    companion object {
        private const val REQ_IMPORT = 1001
    }

    private lateinit var tvStatus: TextView
    private lateinit var btnOpenSettings: Button
    private lateinit var cbEnabled: CheckBox
    private lateinit var cbOverlap: CheckBox
    private lateinit var seekVolume: SeekBar
    private lateinit var cbRandom: CheckBox
    private lateinit var btnImport: Button
    private lateinit var llSoundList: LinearLayout

    private val prefs by lazy {
        getSharedPreferences(SoundEngine.PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val soundEngine by lazy {
        SoundEngine.getInstance(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tv_status)
        btnOpenSettings = findViewById(R.id.btn_open_settings)
        cbEnabled = findViewById(R.id.cb_enabled)
        cbOverlap = findViewById(R.id.cb_overlap)
        seekVolume = findViewById(R.id.seek_volume)
        cbRandom = findViewById(R.id.cb_random)
        btnImport = findViewById(R.id.btn_import)
        llSoundList = findViewById(R.id.ll_sound_list)

        btnOpenSettings.setOnClickListener {
            openAccessibilitySettings()
        }

        cbEnabled.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(SoundEngine.KEY_ENABLED, isChecked).apply()
        }

        cbOverlap.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(SoundEngine.KEY_OVERLAP, isChecked).apply()
        }

        seekVolume.max = 100
        seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    prefs.edit().putInt(SoundEngine.KEY_VOLUME, progress).apply()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        cbRandom.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(SoundEngine.KEY_RANDOM, isChecked).apply()
        }

        btnImport.setOnClickListener {
            pickAudioFile()
        }

        loadPrefsToUi()

        val autoJumped = prefs.getBoolean("auto_jumped", false)
        if (!isAccessibilityServiceEnabled() && !autoJumped) {
            prefs.edit().putBoolean("auto_jumped", true).apply()
            openAccessibilitySettings()
        }

        refreshSoundList()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshSoundList()
    }

    private fun loadPrefsToUi() {
        cbEnabled.isChecked = prefs.getBoolean(SoundEngine.KEY_ENABLED, true)
        cbOverlap.isChecked = prefs.getBoolean(SoundEngine.KEY_OVERLAP, false)
        seekVolume.progress = prefs.getInt(SoundEngine.KEY_VOLUME, 100).coerceIn(0, 100)
        cbRandom.isChecked = prefs.getBoolean(SoundEngine.KEY_RANDOM, true)
    }

    private fun refreshStatus() {
        if (isAccessibilityServiceEnabled()) {
            tvStatus.text = "无障碍服务：已开启"
            tvStatus.setTextColor(Color.parseColor("#2E7D32"))
        } else {
            tvStatus.text = "无障碍服务：未开启（点击下方按钮去开启）"
            tvStatus.setTextColor(Color.parseColor("#C62828"))
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun refreshSoundList() {
        llSoundList.removeAllViews()

        val files = soundEngine.getUserFiles()
        val selectedPath = prefs.getString(SoundEngine.KEY_SELECTED, null)

        if (files.isEmpty()) {
            val hint = TextView(this).apply {
                text = "还没有导入音效，当前使用内置默认滴声。"
                textSize = 14f
                setPadding(0, dp(8), 0, dp(8))
            }
            llSoundList.addView(hint)

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(8))
            }

            val name = TextView(this).apply {
                text = "内置默认滴声"
                textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnPreview = Button(this).apply {
                text = "试听"
                textSize = 13f
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(10), 0, dp(10), 0)
                setOnClickListener {
                    soundEngine.previewDefault()
                }
            }

            row.addView(name)
            row.addView(btnPreview)
            llSoundList.addView(row)
            return
        }

        for (file in files) {
            val isSelected = file.absolutePath == selectedPath

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }

            val name = TextView(this).apply {
                text = if (isSelected) "★ ${file.name}" else file.name
                textSize = 15f
                setSingleLine(true)
                ellipsize = TextUtils.TruncateAt.MIDDLE
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnPreview = Button(this).apply {
                text = "试听"
                textSize = 13f
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(8), 0, dp(8), 0)
                setOnClickListener {
                    soundEngine.previewFile(file)
                }
            }

            val btnSelect = Button(this).apply {
                text = if (isSelected) "已选" else "固定"
                textSize = 13f
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(8), 0, dp(8), 0)
                setOnClickListener {
                    prefs.edit()
                        .putString(SoundEngine.KEY_SELECTED, file.absolutePath)
                        .putBoolean(SoundEngine.KEY_RANDOM, false)
                        .apply()
                    cbRandom.isChecked = false
                    refreshSoundList()
                    Toast.makeText(this@MainActivity, "已设为固定音效", Toast.LENGTH_SHORT).show()
                }
            }

            val btnDelete = Button(this).apply {
                text = "删除"
                textSize = 13f
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(8), 0, dp(8), 0)
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("删除音效")
                        .setMessage("确定删除 ${file.name} 吗？")
                        .setPositiveButton("删除") { _, _ ->
                            if (soundEngine.deleteUserFile(file)) {
                                refreshSoundList()
                                Toast.makeText(this@MainActivity, "已删除", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this@MainActivity, "删除失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }

            row.addView(name)
            row.addView(btnPreview)
            row.addView(btnSelect)
            row.addView(btnDelete)
            llSoundList.addView(row)
        }
    }

    private fun pickAudioFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQ_IMPORT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_IMPORT && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                importAudioUri(uri)
            }
        }
    }

    private fun importAudioUri(uri: Uri) {
        try {
            var displayName: String? = null
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx)
                    }
                }
            }

            val rawName = displayName?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment
                ?: "sound_${System.currentTimeMillis()}"

            var ext = rawName.substringAfterLast('.', "").lowercase()

            if (ext !in listOf("wav", "mp3", "ogg")) {
                val mime = contentResolver.getType(uri)?.lowercase() ?: ""
                ext = when {
                    mime.contains("wav") -> "wav"
                    mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                    mime.contains("ogg") -> "ogg"
                    else -> ""
                }
            }

            if (ext !in listOf("wav", "mp3", "ogg")) {
                Toast.makeText(this, "只支持 wav / mp3 / ogg 文件", Toast.LENGTH_SHORT).show()
                return
            }

            val baseName = rawName.substringBeforeLast('.')
                .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
                .ifBlank { "sound" }

            val dir = File(filesDir, SoundEngine.DIR_NAME).apply { mkdirs() }
            var target = File(dir, "$baseName.$ext")
            if (target.exists()) {
                target = File(dir, "${baseName}_${System.currentTimeMillis()}.$ext")
            }

            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                Toast.makeText(this, "无法读取文件", Toast.LENGTH_SHORT).show()
                return
            }

            if (target.length() <= 44L) {
                target.delete()
                Toast.makeText(this, "文件内容为空或无效", Toast.LENGTH_SHORT).show()
                return
            }

            soundEngine.reloadSounds()
            refreshSoundList()
            Toast.makeText(this, "导入成功：${target.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "导入失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, ClickAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component != null && component == expected) {
                return true
            }
        }
        return false
    }

    private fun openAccessibilitySettings() {
        try {
            val detailIntent = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            detailIntent.putExtra(
                "android.intent.extra.COMPONENT_NAME",
                ComponentName(this, ClickAccessibilityService::class.java).flattenToString()
            )
            if (detailIntent.resolveActivity(packageManager) != null) {
                startActivity(detailIntent)
                return
            }
        } catch (_: Exception) {
        }

        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
        }
    }
}