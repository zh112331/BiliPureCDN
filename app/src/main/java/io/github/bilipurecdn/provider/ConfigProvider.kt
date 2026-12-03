package io.github.bilipurecdn.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import io.github.bilipurecdn.core.CdnNodeCatalog
import io.github.bilipurecdn.core.ShieldConfig

class ConfigProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val ctx = context ?: return MatrixCursor(COLUMNS)
        val cfg = loadConfig(ctx)
        val cursor = MatrixCursor(COLUMNS, 1)
        cursor.addRow(
            arrayOf(
                if (cfg.enabled) 1 else 0,
                if (cfg.blockPcdn) 1 else 0,
                if (cfg.blockMcdnDirect) 1 else 0,
                if (cfg.blockNonStandardPorts) 1 else 0,
                if (cfg.blockMainlandBcache) 1 else 0,
                if (cfg.blockOverseasLiveBadNode) 1 else 0,
                if (cfg.unwrapSmtcdns) 1 else 0,
                if (cfg.hookMossGrpc) 1 else 0,
                cfg.preferredUposHost,
                cfg.preferredLiveHost,
                ShieldConfig.encodeHostList(cfg.selectedAccelNodes),
                ShieldConfig.encodeHostList(cfg.selectedLiveNodes),
                ShieldConfig.encodeHostList(cfg.customNodes),
                if (cfg.btrEnabled) 1 else 0,
                cfg.btrMaxConcurrency,
                cfg.btrChunkSizeKb,
                cfg.btrMaxPoolSize,
                if (cfg.liveMultiLineEnabled) 1 else 0
            )
        )
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.bilipurecdn.config"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "io.github.bilipurecdn.config"
        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/config")
        private const val PREF_NAME = "bilipurecdn_prefs"

        private val COLUMNS = arrayOf(
            "enabled",
            "blockPcdn",
            "blockMcdnDirect",
            "blockNonStandardPorts",
            "blockMainlandBcache",
            "blockOverseasLiveBadNode",
            "unwrapSmtcdns",
            "hookMossGrpc",
            "preferredUposHost",
            "preferredLiveHost",
            "selectedAccelNodes",
            "selectedLiveNodes",
            "customNodes",
            "btrEnabled",
            "btrMaxConcurrency",
            "btrChunkSizeKb",
            "btrMaxPoolSize",
            "liveMultiLineEnabled"
        )

        private fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        fun loadConfig(context: Context): ShieldConfig {
            val p = prefs(context)
            val selected = if (p.contains("selectedAccelNodes")) {
                ShieldConfig.decodeHostList(p.getString("selectedAccelNodes", ""))
            } else {
                CdnNodeCatalog.DEFAULT_SELECTED_NODES
            }
            val selectedLive = if (p.contains("selectedLiveNodes")) {
                ShieldConfig.decodeHostList(p.getString("selectedLiveNodes", ""))
            } else {
                CdnNodeCatalog.DEFAULT_SELECTED_LIVE_NODES
            }
            val custom = ShieldConfig.decodeHostList(p.getString("customNodes", ""))
            return ShieldConfig(
                enabled = p.getBoolean("enabled", true),
                blockPcdn = p.getBoolean("blockPcdn", true),
                blockMcdnDirect = p.getBoolean("blockMcdnDirect", true),
                blockNonStandardPorts = p.getBoolean("blockNonStandardPorts", true),
                blockMainlandBcache = p.getBoolean("blockMainlandBcache", true),
                blockOverseasLiveBadNode = p.getBoolean("blockOverseasLiveBadNode", true),
                unwrapSmtcdns = p.getBoolean("unwrapSmtcdns", true),
                hookMossGrpc = p.getBoolean("hookMossGrpc", false),
                preferredUposHost = p.getString("preferredUposHost", CdnNodeCatalog.DEFAULT_PREFERRED_HOST)
                    ?: CdnNodeCatalog.DEFAULT_PREFERRED_HOST,
                preferredLiveHost = p.getString("preferredLiveHost", CdnNodeCatalog.DEFAULT_LIVE_HOST)
                    ?: CdnNodeCatalog.DEFAULT_LIVE_HOST,
                selectedAccelNodes = selected,
                selectedLiveNodes = selectedLive,
                customNodes = custom,
                btrEnabled = p.getBoolean("btrEnabled", false),
                btrMaxConcurrency = p.getInt("btrMaxConcurrency", 4),
                btrChunkSizeKb = p.getInt("btrChunkSizeKb", 512),
                btrMaxPoolSize = p.getInt("btrMaxPoolSize", 6),
                liveMultiLineEnabled = p.getBoolean("liveMultiLineEnabled", false)
            )
        }

        fun saveConfig(context: Context, cfg: ShieldConfig) {
            prefs(context).edit()
                .putBoolean("enabled", cfg.enabled)
                .putBoolean("blockPcdn", cfg.blockPcdn)
                .putBoolean("blockMcdnDirect", cfg.blockMcdnDirect)
                .putBoolean("blockNonStandardPorts", cfg.blockNonStandardPorts)
                .putBoolean("blockMainlandBcache", cfg.blockMainlandBcache)
                .putBoolean("blockOverseasLiveBadNode", cfg.blockOverseasLiveBadNode)
                .putBoolean("unwrapSmtcdns", cfg.unwrapSmtcdns)
                .putBoolean("hookMossGrpc", cfg.hookMossGrpc)
                .putString("preferredUposHost", cfg.preferredUposHost)
                .putString("preferredLiveHost", cfg.preferredLiveHost)
                .putString("selectedAccelNodes", ShieldConfig.encodeHostList(cfg.selectedAccelNodes))
                .putString("selectedLiveNodes", ShieldConfig.encodeHostList(cfg.selectedLiveNodes))
                .putString("customNodes", ShieldConfig.encodeHostList(cfg.customNodes))
                .putBoolean("btrEnabled", cfg.btrEnabled)
                .putInt("btrMaxConcurrency", cfg.btrMaxConcurrency)
                .putInt("btrChunkSizeKb", cfg.btrChunkSizeKb)
                .putInt("btrMaxPoolSize", cfg.btrMaxPoolSize)
                .putBoolean("liveMultiLineEnabled", cfg.liveMultiLineEnabled)
                .apply()
        }

        fun queryFromHostApp(hostContext: Context): ShieldConfig? {
            return try {
                hostContext.contentResolver.query(CONTENT_URI, null, null, null, null)?.use { c ->
                    if (!c.moveToFirst()) return null
                    ShieldConfig(
                        enabled = c.getInt(0) == 1,
                        blockPcdn = c.getInt(1) == 1,
                        blockMcdnDirect = c.getInt(2) == 1,
                        blockNonStandardPorts = c.getInt(3) == 1,
                        blockMainlandBcache = c.getInt(4) == 1,
                        blockOverseasLiveBadNode = c.getInt(5) == 1,
                        unwrapSmtcdns = c.getInt(6) == 1,
                        hookMossGrpc = c.getInt(7) == 1,
                        preferredUposHost = c.getString(8) ?: CdnNodeCatalog.DEFAULT_PREFERRED_HOST,
                        preferredLiveHost = c.getString(9) ?: CdnNodeCatalog.DEFAULT_LIVE_HOST,
                        selectedAccelNodes = ShieldConfig.decodeHostList(c.getString(10)),
                        selectedLiveNodes = ShieldConfig.decodeHostList(c.getString(11)),
                        customNodes = ShieldConfig.decodeHostList(c.getString(12)),
                        btrEnabled = c.getInt(13) == 1,
                        btrMaxConcurrency = c.getInt(14),
                        btrChunkSizeKb = c.getInt(15),
                        btrMaxPoolSize = c.getInt(16),
                        liveMultiLineEnabled = c.getInt(17) == 1
                    )
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
