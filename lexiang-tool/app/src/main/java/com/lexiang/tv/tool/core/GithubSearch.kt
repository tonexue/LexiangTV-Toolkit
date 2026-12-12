package com.lexiang.tv.tool.core

import org.json.JSONObject

/** Parses the repository search response into the few fields the app actually shows. */
object GithubSearch {

    fun repos(text: String): List<GithubRepoHit> = runCatching {
        val root = JSONObject(text)
        val array = root.optJSONArray("items") ?: return emptyList()
        (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val repo = item.optString("full_name")
            if (repo.isBlank()) return@mapNotNull null
            GithubRepoHit(
                repo = repo,
                name = item.optString("name").ifBlank { repo.substringAfterLast('/') },
                desc = item.optString("description").ifBlank { "没有简介" },
                url = item.optString("html_url").ifBlank { "https://github.com/$repo" },
                stars = item.optInt("stargazers_count", 0),
            )
        }
    }.getOrDefault(emptyList())
}
