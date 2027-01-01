package eu.w0x7ce.serein.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.data.ClashYamlParser
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.YamlProfile
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.PushSubpageTopBar
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette

@Composable
fun YamlEditorScreen(
    profile: YamlProfile,
    onCancel: () -> Unit,
    onApply: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    var yamlText by remember(profile.id) { mutableStateOf(profile.yamlSource) }
    val validation = remember(yamlText) { ClashYamlParser.validateYaml(yamlText) }
    val lineCount = remember(yamlText) { yamlText.count { it == '\n' } + 1 }

    fun appendSnippet(snippet: String) {
        val clean = yamlText.trimEnd()
        yamlText = if (clean.contains("\nrules:") || clean.startsWith("rules:")) {
            "$clean\n  $snippet\n"
        } else {
            "$clean\n\nrules:\n  $snippet\n"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .navigationBarsPadding()
            .imePadding()
    ) {
        PushSubpageTopBar(
            title = profile.name,
            cancelLabel = strings.common.cancel,
            doneLabel = strings.common.apply,
            doneEnabled = validation.isValid,
            onCancel = onCancel,
            onDone = { onApply(yamlText) }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Validation Status Bar
            InsetGroupedCard(cornerRadius = 16.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (validation.isValid) {
                                strings.yamlEditor.valid
                            } else {
                                validation.error ?: strings.yamlEditor.invalidFallback
                            },
                            color = if (validation.isValid) palette.success else palette.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.fmt(
                                strings.yamlEditor.summaryTemplate,
                                validation.proxyCount,
                                validation.groupCount,
                                validation.ruleCount
                            ),
                            color = palette.muted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (validation.warnings.isNotEmpty()) {
                        Text(
                            text = validation.warnings.first(),
                            color = palette.warning,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Quick Snippet Insert Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SnippetChip(
                    label = "+ DOMAIN-REGEX",
                    onClick = { appendSnippet("- DOMAIN-REGEX,^(.+\\.)?(openai|claude)\\.com$,Proxy") }
                )
                SnippetChip(
                    label = "+ DOMAIN-SUFFIX",
                    onClick = { appendSnippet("- DOMAIN-SUFFIX,github.com,Proxy") }
                )
                SnippetChip(
                    label = "+ GEOIP,CN",
                    onClick = { appendSnippet("- GEOIP,CN,DIRECT,no-resolve") }
                )
            }

            // Monospace Source Editor with Synchronized Line Numbers
            InsetGroupedCard(
                modifier = Modifier.weight(1f),
                cornerRadius = 18.dp
            ) {
                val verticalScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(verticalScroll)
                        .padding(vertical = 12.dp)
                ) {
                    // Line Numbers Gutter
                    Column(
                        modifier = Modifier
                            .widthIn(min = 38.dp)
                            .padding(start = 10.dp, end = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        for (line in 1..lineCount) {
                            Text(
                                text = line.toString(),
                                color = palette.muted.copy(alpha = 0.55f),
                                fontSize = 12.sp,
                                lineHeight = 19.sp,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.End
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .background(palette.hairline.copy(alpha = 0.6f))
                            .widthIn(min = 0.5.dp, max = 0.5.dp)
                    )

                    BasicTextField(
                        value = yamlText,
                        onValueChange = { yamlText = it },
                        textStyle = TextStyle(
                            color = palette.ink,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SnippetChip(
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = palette.card,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, palette.cardBorder)
    ) {
        Text(
            text = label,
            color = palette.accent,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}
