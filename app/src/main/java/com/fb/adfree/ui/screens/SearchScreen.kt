package com.fb.adfree.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fb.adfree.domain.SearchFilter
import com.fb.adfree.domain.SearchResults
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun SearchScreen(
    query: String,
    activeFilter: SearchFilter,
    recentSearches: List<String>,
    results: SearchResults,
    mediaImageLoader: MediaImageLoader?,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onClearRecent: () -> Unit,
    onPersonClick: (String) -> Unit,
    onGroupClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Surface)
            .testTag("search_screen")
    ) {
        // Top search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FbSpacing.Xs, vertical = FbSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xxs)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("search_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmitQuery(query) }),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = FbColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.testTag("search_clear_query")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_input")
            )
            if (query.isNotBlank()) {
                TextButton(
                    onClick = { onSubmitQuery(query) },
                    modifier = Modifier.testTag("search_submit_btn")
                ) {
                    Text("Go", color = FbColors.Blue)
                }
            }
        }

        // Category filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = FbSpacing.Md),
            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
            modifier = Modifier.padding(bottom = FbSpacing.Xs)
        ) {
            items(SearchFilter.entries) { filter ->
                val selected = activeFilter == filter
                val label = when (filter) {
                    SearchFilter.ALL -> "All"
                    SearchFilter.PEOPLE -> "People"
                    SearchFilter.POSTS -> "Posts"
                    SearchFilter.GROUPS -> "Groups"
                }
                FilterChip(
                    selected = selected,
                    onClick = { onFilterChange(filter) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FbColors.BlueTint,
                        selectedLabelColor = FbColors.Blue
                    ),
                    modifier = Modifier.testTag("search_filter_${filter.name.lowercase()}")
                )
            }
        }
        HorizontalDivider(color = FbColors.Divider)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("search_list"),
            contentPadding = PaddingValues(vertical = FbSpacing.Xs)
        ) {
            if (query.isBlank()) {
                item(key = "recent_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (recentSearches.isNotEmpty()) {
                            Text(
                                text = "Clear all",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.Blue,
                                modifier = Modifier
                                    .clickable { onClearRecent() }
                                    .testTag("search_clear_recent")
                            )
                        }
                    }
                }
                if (recentSearches.isEmpty()) {
                    item(key = "recent_empty") {
                        Text(
                            text = "Search people, posts, or groups",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FbColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm)
                        )
                    }
                } else {
                    itemsIndexed(recentSearches) { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onQueryChange(item)
                                    onSubmitQuery(item)
                                }
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm)
                                .testTag("recent_search_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = FbColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                val hasAny = results.people.isNotEmpty() ||
                    results.groups.isNotEmpty() ||
                    results.posts.isNotEmpty()

                if (!hasAny) {
                    item(key = "no_results") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(FbSpacing.Xl),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No results for \"$query\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = FbColors.TextSecondary
                            )
                        }
                    }
                }

                if (results.people.isNotEmpty()) {
                    item(key = "people_header") {
                        SectionTitle("People")
                    }
                    items(results.people, key = { "person_${it.id}" }) { person ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSubmitQuery(query)
                                    onPersonClick(person.id)
                                }
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs)
                                .testTag("search_person_${person.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FbAvatar(
                                initials = person.avatarInitials,
                                colorHex = person.avatarColorHex,
                                avatarUrl = person.avatarUrl,
                                mediaImageLoader = mediaImageLoader,
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(FbSpacing.Sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                val subtitle = listOf(person.workplace, person.city)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FbColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (results.groups.isNotEmpty()) {
                    item(key = "groups_header") {
                        SectionTitle("Groups")
                    }
                    items(results.groups, key = { "grp_${it.id}" }) { group ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSubmitQuery(query)
                                    onGroupClick(group.id)
                                }
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs)
                                .testTag("search_group_${group.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(group.coverColorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = group.name.take(2).uppercase(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Spacer(modifier = Modifier.width(FbSpacing.Sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${group.category} · ${group.memberCountLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FbColors.TextSecondary
                                )
                            }
                        }
                    }
                }

                if (results.posts.isNotEmpty()) {
                    item(key = "posts_header") {
                        SectionTitle("Posts")
                    }
                    items(results.posts, key = { "post_${it.id}" }) { post ->
                        Surface(
                            color = FbColors.InputFill,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FbColors.Divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xxs)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSubmitQuery(query)
                                    onPostClick(post.id)
                                }
                                .testTag("search_post_${post.id}")
                        ) {
                            Column(modifier = Modifier.padding(FbSpacing.Sm)) {
                                Text(
                                    text = "${post.authorName} · ${post.timestampLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = FbColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = post.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs)
    )
}
