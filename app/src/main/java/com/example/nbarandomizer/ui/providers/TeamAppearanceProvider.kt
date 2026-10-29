package com.example.nbarandomizer.ui.providers

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.util.Log
import java.io.IOException
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class TeamAppearance(val gradientColors: IntArray, val logoUri: Uri)

class TeamAppearanceProvider private constructor(private val appearances: Map<String, TeamAppearance>) {
    fun find(team: String): TeamAppearance? = appearances[team.trim().uppercase(Locale.ROOT)]
        ?: TeamNameResolver.resolve(team)?.let(appearances::get)

    companion object {
        private const val TAG = "TeamAppearanceProvider"
        private var instance: TeamAppearanceProvider? = null

        @Synchronized
        fun get(context: Context): TeamAppearanceProvider = instance
            ?: TeamAppearanceProvider(load(context.applicationContext)).also { instance = it }

        private fun load(context: Context): Map<String, TeamAppearance> {
            val entries = try {
                val content = context.assets.open("teams.json").bufferedReader().use { it.readText() }
                Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, TeamAppearanceAsset>>(content)
            } catch (error: IOException) {
                Log.w(TAG, "Could not read team appearances", error)
                return emptyMap()
            } catch (error: SerializationException) {
                Log.w(TAG, "Could not decode team appearances", error)
                return emptyMap()
            }

            return entries.mapNotNull { (team, asset) ->
                try {
                    require(asset.gradientColors.size >= 2)
                    require(asset.logoPath.startsWith("team_logos/") && ".." !in asset.logoPath)
                    team.uppercase(Locale.ROOT) to TeamAppearance(
                        asset.gradientColors.map(Color::parseColor).toIntArray(),
                        Uri.parse("file:///android_asset/${asset.logoPath}")
                    )
                } catch (error: IllegalArgumentException) {
                    Log.w(TAG, "Invalid appearance for $team", error)
                    null
                }
            }.toMap()
        }
    }

    @Serializable
    private data class TeamAppearanceAsset(
        val gradientColors: List<String>,
        val logoPath: String
    )
}
