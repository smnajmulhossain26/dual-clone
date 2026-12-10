package com.dualclone.data

import android.content.Context
import com.dualclone.model.CloneInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Stores the list of clones DualClone created, as a small JSON file in the
 * app's private files directory. This is only bookkeeping — the clones
 * themselves are real installed apps managed by Android, not by this file.
 */
class CloneRepository(context: Context) {

    private val file = File(context.filesDir, "clones.json")

    @Synchronized
    fun getAllClones(): List<CloneInfo> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).map { index -> fromJson(array.getJSONObject(index)) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun addClone(clone: CloneInfo) {
        val clones = getAllClones().toMutableList()
        clones.removeAll { it.clonePackage == clone.clonePackage }
        clones.add(clone)
        save(clones)
    }

    @Synchronized
    fun removeClone(id: String) {
        save(getAllClones().filter { it.id != id })
    }

    private fun save(clones: List<CloneInfo>) {
        val array = JSONArray()
        for (clone in clones) array.put(toJson(clone))
        file.writeText(array.toString())
    }

    private fun toJson(clone: CloneInfo): JSONObject = JSONObject().apply {
        put("id", clone.id)
        put("originalPackage", clone.originalPackage)
        put("originalLabel", clone.originalLabel)
        put("clonePackage", clone.clonePackage)
        put("cloneNumber", clone.cloneNumber)
        put("label", clone.label)
        put("labelChanged", clone.labelChanged)
        put("apkSizeBytes", clone.apkSizeBytes)
        put("createdAt", clone.createdAt)
    }

    private fun fromJson(json: JSONObject): CloneInfo = CloneInfo(
        id = json.optString("id"),
        originalPackage = json.optString("originalPackage"),
        originalLabel = json.optString("originalLabel"),
        clonePackage = json.optString("clonePackage"),
        cloneNumber = json.optInt("cloneNumber", 1),
        label = json.optString("label"),
        labelChanged = json.optBoolean("labelChanged", true),
        apkSizeBytes = json.optLong("apkSizeBytes", 0),
        createdAt = json.optLong("createdAt", 0)
    )
}
