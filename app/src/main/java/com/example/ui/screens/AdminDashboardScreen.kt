package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FeatureConfig
import com.example.data.model.SystemLogEntry
import com.example.data.model.UserProfile
import com.example.ui.StreamState
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.DarkObsidian
import com.example.ui.theme.DarkOutline
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceBright
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SilverText
import com.example.ui.theme.StatusError

@Composable
fun AdminDashboardScreen(
    adminUsersState: StreamState<List<UserProfile>>,
    adminLogsState: StreamState<List<SystemLogEntry>>,
    featureConfig: FeatureConfig,
    currentUserId: String,
    onBack: () -> Unit,
    onTogglePlan: (UserProfile) -> Unit,
    onToggleBan: (UserProfile) -> Unit,
    onSaveFeatureConfig: (FeatureConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var draftConfig by remember { mutableStateOf(featureConfig) }

    LaunchedEffect(featureConfig) {
        draftConfig = featureConfig
    }

    val users = (adminUsersState as? StreamState.Success)?.data.orEmpty()
    val logs = (adminLogsState as? StreamState.Success)?.data.orEmpty()
    val proCount = users.count { it.plan == "PRO" }
    val totalRequests = users.sumOf { it.totalRequests }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkObsidian),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("admin_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(id = R.string.back_cd),
                        tint = SilverText
                    )
                }
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = NeonViolet)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Admin Dashboard", style = MaterialTheme.typography.titleLarge, color = SilverText)
                    Text("Users, API usage, feature flags & error logs", style = MaterialTheme.typography.bodySmall, color = MutedSilver)
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = DarkSurface,
                contentColor = NeonViolet
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Users (${users.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Features") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Logs (${logs.size})") }
                )
            }

            when (selectedTab) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatPill("Users", users.size.toString(), NeonViolet, Modifier.weight(1f))
                            StatPill("Pro", proCount.toString(), CyberTeal, Modifier.weight(1f))
                            StatPill("API Calls", totalRequests.toString(), PlasmaMagenta, Modifier.weight(1f))
                            StatPill("Errors", logs.size.toString(), StatusError, Modifier.weight(1f))
                        }

                        when (adminUsersState) {
                            is StreamState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = NeonViolet)
                                }
                            }
                            is StreamState.Error -> {
                                Text(
                                    text = adminUsersState.message,
                                    color = StatusError,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                            is StreamState.Success -> {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(users, key = { it.userId.ifBlank { it.id } }) { u ->
                                        val isSelf = u.userId == currentUserId
                                        Surface(
                                            color = DarkSurfaceElevated,
                                            shape = RoundedCornerShape(16.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (u.banned) StatusError.copy(alpha = 0.6f) else DarkOutline
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = u.displayName + if (isSelf) " (You)" else "",
                                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = SilverText,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "UID: ${u.userId.take(10)} • Today: ${u.dailyRequestsUsed} • Total: ${u.totalRequests}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MutedSilver
                                                        )
                                                    }
                                                    Surface(
                                                        color = if (u.plan == "PRO") CyberTeal.copy(alpha = 0.2f) else DarkSurfaceBright,
                                                        shape = RoundedCornerShape(8.dp)
                                                    ) {
                                                        Text(
                                                            text = u.plan,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = if (u.plan == "PRO") CyberTeal else NeonViolet,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = { onTogglePlan(u) },
                                                        border = BorderStroke(1.dp, CyberTeal),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(
                                                            text = if (u.plan == "PRO") "Set Free" else "Grant Pro",
                                                            color = CyberTeal
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onToggleBan(u) },
                                                        enabled = !isSelf,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (isSelf) DarkOutline else StatusError.copy(alpha = 0.7f)
                                                        ),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(
                                                            text = if (u.banned) "Unban" else "Ban User",
                                                            color = if (isSelf) MutedSilver else StatusError
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FeatureToggleCard(
                            title = "AI Image Generator & Editor",
                            checked = draftConfig.imageGenEnabled,
                            onCheckedChange = { draftConfig = draftConfig.copy(imageGenEnabled = it) }
                        )
                        FeatureToggleCard(
                            title = "AI Video Studio & Reels",
                            checked = draftConfig.videoGenEnabled,
                            onCheckedChange = { draftConfig = draftConfig.copy(videoGenEnabled = it) }
                        )
                        FeatureToggleCard(
                            title = "AI Coding Assistant",
                            checked = draftConfig.codeHelperEnabled,
                            onCheckedChange = { draftConfig = draftConfig.copy(codeHelperEnabled = it) }
                        )
                        FeatureToggleCard(
                            title = "AI Game Creator & HTML5 Runner",
                            checked = draftConfig.gameCreatorEnabled,
                            onCheckedChange = { draftConfig = draftConfig.copy(gameCreatorEnabled = it) }
                        )
                        FeatureToggleCard(
                            title = "AI Document Tools & PDF Reader",
                            checked = draftConfig.docToolsEnabled,
                            onCheckedChange = { draftConfig = draftConfig.copy(docToolsEnabled = it) }
                        )

                        QuotaStepperCard(
                            label = "Free Plan Daily Limit",
                            value = draftConfig.freeDailyLimit,
                            onDecrease = {
                                draftConfig = draftConfig.copy(
                                    freeDailyLimit = (draftConfig.freeDailyLimit - 5L).coerceAtLeast(5L)
                                )
                            },
                            onIncrease = {
                                draftConfig = draftConfig.copy(
                                    freeDailyLimit = (draftConfig.freeDailyLimit + 5L).coerceAtMost(500L)
                                )
                            }
                        )

                        QuotaStepperCard(
                            label = "Pro Plan Daily Limit",
                            value = draftConfig.proDailyLimit,
                            onDecrease = {
                                draftConfig = draftConfig.copy(
                                    proDailyLimit = (draftConfig.proDailyLimit - 50L).coerceAtLeast(50L)
                                )
                            },
                            onIncrease = {
                                draftConfig = draftConfig.copy(
                                    proDailyLimit = (draftConfig.proDailyLimit + 50L).coerceAtMost(5000L)
                                )
                            }
                        )

                        Button(
                            onClick = { onSaveFeatureConfig(draftConfig) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonViolet,
                                contentColor = Color(0xFF150028)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("admin_save_config_button")
                        ) {
                            Text("Save Feature & Quota Settings", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                else -> {
                    when (adminLogsState) {
                        is StreamState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = NeonViolet)
                            }
                        }
                        is StreamState.Error -> {
                            Text(adminLogsState.message, color = StatusError, modifier = Modifier.padding(16.dp))
                        }
                        is StreamState.Success -> {
                            if (logs.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("No system error logs recorded.", color = MutedSilver)
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(logs, key = { it.id.ifBlank { it.hashCode().toString() } }) { entry ->
                                        Surface(
                                            color = DarkSurface,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = "${entry.feature} • ${entry.severity} • UID ${entry.userId.take(8)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StatusError
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(entry.message, style = MaterialTheme.typography.bodySmall, color = SilverText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, DarkOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = tint)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MutedSilver)
        }
    }
}

@Composable
private fun FeatureToggleCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DarkOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = SilverText, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = NeonViolet,
                    uncheckedTrackColor = DarkSurfaceBright
                )
            )
        }
    }
}

@Composable
private fun QuotaStepperCard(
    label: String,
    value: Long,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DarkOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = SilverText)
                Text("$value requests / day", style = MaterialTheme.typography.bodySmall, color = CyberTeal)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrease) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease limit", tint = MutedSilver)
                }
                Text(value.toString(), style = MaterialTheme.typography.titleMedium, color = NeonViolet)
                IconButton(onClick = onIncrease) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase limit", tint = CyberTeal)
                }
            }
        }
    }
}
