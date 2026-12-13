package com.gitstudio.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitstudio.editor.UiState
import com.gitstudio.editor.ui.components.MetricTile
import com.gitstudio.editor.ui.components.SectionCard
import com.gitstudio.editor.ui.theme.GitTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun StatsScreen(state: UiState) {
    val palette = GitTheme.palette

    val byDay = remember(state.commits) {
        val fmt = SimpleDateFormat("MM-dd", Locale.getDefault())
        val cal = Calendar.getInstance()
        val days = (13 downTo 0).map { offset ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, -offset)
            fmt.format(c.time) to 0
        }.toMutableList()

        state.commits.forEach { commit ->
            if (commit.timeSeconds > 0) {
                val label = fmt.format(Date(commit.timeSeconds * 1000))
                val index = days.indexOfFirst { it.first == label }
                if (index >= 0) days[index] = label to (days[index].second + 1)
            }
        }
        days
    }

    val byAuthor = remember(state.commits) {
        state.commits.groupingBy { it.author.ifBlank { "未知" } }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(6)
    }

    val activeDays = byDay.count { it.second > 0 }
    val maxCount = (byDay.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Insights, null, tint = palette.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("仓库统计", style = MaterialTheme.typography.headlineSmall, color = palette.text)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(state.commitCount.toString(), "总提交", Modifier.weight(1f))
                MetricTile("$activeDays", "近 14 天活跃", Modifier.weight(1f))
                MetricTile("${byAuthor.size}", "贡献者", Modifier.weight(1f))
            }
        }

        item {
            SectionCard(title = "近 14 天提交节奏", subtitle = "每一根柱子是一天") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    byDay.forEach { (label, count) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                Modifier
                                    .width(10.dp)
                                    .fillMaxHeight((count.toFloat() / maxCount).coerceAtLeast(0.02f) * 0.82f)
                                    .background(
                                        if (count > 0) palette.primary else palette.surfaceSunken,
                                        RoundedCornerShape(4.dp)
                                    )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                label.takeLast(2),
                                fontSize = 9.sp,
                                color = palette.textTertiary
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "贡献者", subtitle = "按提交数排序") {
                if (byAuthor.isEmpty()) {
                    Text(
                        "还没有提交记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                } else {
                    Column {
                        byAuthor.forEach { (author, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(26.dp)
                                        .background(palette.primarySoft, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        author.take(1).uppercase(),
                                        color = palette.primaryDeep,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    author,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.text,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "$count 次",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textTertiary
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "当前状态", subtitle = "本地仓库概览") {
                Column {
                    StatLine("当前分支", state.branch)
                    StatLine("分支总数", state.branches.size.toString())
                    StatLine("待处理变更", state.changedCount.toString())
                    StatLine("已暂存", state.stagedCount.toString())
                    StatLine("快照备份", state.snapshots.size.toString())
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    val palette = GitTheme.palette
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.text,
            textAlign = TextAlign.End
        )
    }
}