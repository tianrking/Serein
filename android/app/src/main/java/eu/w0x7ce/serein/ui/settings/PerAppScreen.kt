package eu.w0x7ce.serein.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.model.PerAppItem
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.PushSubpageTopBar
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette

@Composable
fun PerAppScreen(
    apps: List<PerAppItem>,
    onBack: () -> Unit,
    onToggleBypass: (String) -> Unit,
    onSetAllBypass: (Boolean) -> Unit,
    onRefreshApps: () -> Unit
) {
    val palette = LocalSereinPalette.current
    var query by remember { mutableStateOf("") }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    val directCount = remember(apps) { apps.count { it.directBypass } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        PushSubpageTopBar(
            title = "分应用代理",
            cancelLabel = "返回",
            doneLabel = "刷新",
            onCancel = onBack,
            onDone = onRefreshApps
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "开启开关后，对应应用流量将直接绕过 Serein 加密隧道直连物理网络（当前 $directCount 个应用直连）。",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            // Search input + batch actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.secondary)
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = "搜索应用名称或包名",
                                color = palette.muted,
                                fontSize = 14.sp
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.ink,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "全部经由代理",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { onSetAllBypass(false) }
                        )
                        Text(
                            text = "全部设为直连",
                            color = palette.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { onSetAllBypass(true) }
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = "已安装应用 (${filtered.size})")
                    InsetGroupedCard {
                        if (filtered.isEmpty()) {
                            Text(
                                text = "没有匹配的应用",
                                color = palette.muted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
                            )
                        } else {
                            filtered.forEachIndexed { idx, app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onToggleBypass(app.packageName) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            color = palette.ink,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            color = palette.muted,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    AppleToggleSwitch(
                                        checked = app.directBypass,
                                        onCheckedChange = { onToggleBypass(app.packageName) },
                                        small = true
                                    )
                                }
                                if (idx < filtered.lastIndex) {
                                    InsetHairline(startIndent = 16.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
