package com.example.nbarandomizer.ui.providers

internal object TeamNameResolver {
    private val whitespace = Regex("[\\s\\u00A0]+")
    private val names = mapOf(
        "ATL" to listOf("Atlanta Hawks"),
        "BKN" to listOf("Brooklyn Nets", "New Jersey Nets"),
        "BOS" to listOf("Boston Celtics"),
        "CHA" to listOf("Charlotte Hornets", "Charlotte Bobcats"),
        "CHI" to listOf("Chicago Bulls"),
        "CLE" to listOf("Cleveland Cavaliers"),
        "DAL" to listOf("Dallas Mavericks"),
        "DEN" to listOf("Denver Nuggets"),
        "DET" to listOf("Detroit Pistons"),
        "GSW" to listOf("Golden State Warriors", "San Francisco Warriors", "Philadelphia Warriors"),
        "HOU" to listOf("Houston Rockets", "San Diego Rockets"),
        "IND" to listOf("Indiana Pacers"),
        "LAC" to listOf("Los Angeles Clippers", "LA Clippers", "L.A. Clippers", "San Diego Clippers", "Buffalo Braves"),
        "LAL" to listOf("Los Angeles Lakers", "LA Lakers", "L.A. Lakers", "Minneapolis Lakers"),
        "MEM" to listOf("Memphis Grizzlies", "Vancouver Grizzlies"),
        "MIA" to listOf("Miami Heat"),
        "MIL" to listOf("Milwaukee Bucks"),
        "MIN" to listOf("Minnesota Timberwolves"),
        "NOP" to listOf("New Orleans Pelicans", "New Orleans Hornets", "New Orleans/Oklahoma City Hornets"),
        "NYK" to listOf("New York Knicks", "New York Knickerbockers"),
        "OKC" to listOf("Oklahoma City Thunder", "Seattle SuperSonics", "Seattle Super Sonics"),
        "ORL" to listOf("Orlando Magic"),
        "PHI" to listOf("Philadelphia 76ers", "Philadelphia Sixers", "Syracuse Nationals"),
        "PHX" to listOf("Phoenix Suns"),
        "POR" to listOf("Portland Trail Blazers", "Portland Trailblazers"),
        "SAC" to listOf("Sacramento Kings", "Kansas City Kings", "Kansas City-Omaha Kings", "Cincinnati Royals", "Rochester Royals"),
        "SAS" to listOf("San Antonio Spurs", "Dallas Chaparrals", "Texas Chaparrals"),
        "TOR" to listOf("Toronto Raptors"),
        "UTA" to listOf("Utah Jazz", "New Orleans Jazz"),
        "WAS" to listOf("Washington Wizards", "Washington Bullets", "Baltimore Bullets", "Capital Bullets")
    )

    fun resolve(team: String): String? {
        val normalized = team.replace(whitespace, " ").trim()
        return names.entries.firstOrNull { (_, fullNames) ->
            fullNames.any { normalized.contains(it, ignoreCase = true) }
        }?.key
    }
}
