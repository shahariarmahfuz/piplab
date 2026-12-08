package com.example.ui.packages

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.RuntimeStatus
import com.example.model.InstalledPackage
import com.example.model.QuickPackageInfo
import com.example.model.StarterTemplates
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun PipManagerScreen(
    runtimeStatus: RuntimeStatus,
    installedPackages: List<InstalledPackage>,
    savedUserPackages: List<String>,
    installingPackage: String?,
    packageLogs: List<String>,
    onBack: () -> Unit,
    onInstallPackage: (String) -> Unit,
    onUninstallPackage: (String) -> Unit,
    onRefreshLibraries: () -> Unit,
    onClearLogs: () -> Unit
) {
    BackHandler(onBack = onBack)

    val ideColors = LocalIdeColors.current
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        onRefreshLibraries()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("pip_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_to_editor)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.packages_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            installingPackage != null -> "Working on $installingPackage..."
                            runtimeStatus == RuntimeStatus.LOADING -> "Waiting for Python 3.12..."
                            else -> "Pyodide micropip · ${installedPackages.size} libraries"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (installingPackage != null) ideColors.runAmber else ideColors.readyGreen
                    )
                }

                IconButton(
                    onClick = onRefreshLibraries,
                    enabled = runtimeStatus == RuntimeStatus.READY,
                    modifier = Modifier.testTag("pip_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh installed libraries",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Pydroid 3-style Install / Libraries Tabs
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = ideColors.runAmber,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = ideColors.runAmber
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Text(
                        text = stringResource(R.string.pip_tab_install).uppercase(),
                        fontWeight = FontWeight.Bold
                    )
                },
                modifier = Modifier.testTag("pip_tab_install")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    onRefreshLibraries()
                },
                text = {
                    Text(
                        text = "${stringResource(R.string.pip_tab_libraries).uppercase()} (${installedPackages.size})",
                        fontWeight = FontWeight.Bold
                    )
                },
                modifier = Modifier.testTag("pip_tab_libraries")
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (selectedTab == 0) {
            PipInstallTab(
                runtimeStatus = runtimeStatus,
                installedPackages = installedPackages,
                installingPackage = installingPackage,
                packageLogs = packageLogs,
                onInstallPackage = onInstallPackage,
                onClearLogs = onClearLogs
            )
        } else {
            PipLibrariesTab(
                installedPackages = installedPackages,
                savedUserPackages = savedUserPackages,
                installingPackage = installingPackage,
                runtimeStatus = runtimeStatus,
                onUninstallPackage = onUninstallPackage
            )
        }
    }
}

@Composable
private fun PipInstallTab(
    runtimeStatus: RuntimeStatus,
    installedPackages: List<InstalledPackage>,
    installingPackage: String?,
    packageLogs: List<String>,
    onInstallPackage: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    val ideColors = LocalIdeColors.current
    var packageInput by remember { mutableStateOf("") }
    val logListState = rememberLazyListState()
    val installedNames = remember(installedPackages) {
        installedPackages.map { it.name.lowercase() }.toSet()
    }
    val canInstall = runtimeStatus == RuntimeStatus.READY && installingPackage == null

    LaunchedEffect(packageLogs.size) {
        if (packageLogs.isNotEmpty()) {
            logListState.animateScrollToItem(packageLogs.lastIndex)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pip_install_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Package name input + prominent INSTALL button
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.packages_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = packageInput,
                            onValueChange = { packageInput = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.packages_input_hint),
                                    fontFamily = CodeFontFamily,
                                    fontSize = 13.sp
                                )
                            },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = CodeFontFamily,
                                fontSize = 14.sp
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (canInstall && packageInput.isNotBlank()) {
                                        onInstallPackage(packageInput)
                                        packageInput = ""
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ideColors.runAmber,
                                cursorColor = ideColors.runAmber
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("package_name_input")
                        )

                        Button(
                            onClick = {
                                if (packageInput.isNotBlank()) {
                                    onInstallPackage(packageInput)
                                    packageInput = ""
                                }
                            },
                            enabled = canInstall && packageInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ideColors.runAmber,
                                contentColor = ideColors.onRunAmber
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("install_package_button")
                        ) {
                            if (installingPackage != null) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ideColors.onRunAmber
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.action_install).uppercase(),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Scrollable Installation Log
        if (packageLogs.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ideColors.terminalBackground,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.pip_install_log_title).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ideColors.cyanAccent
                            )
                            TextButton(
                                onClick = onClearLogs,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Clear", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyColumn(
                            state = logListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp, max = 160.dp)
                                .testTag("pip_install_log"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(packageLogs) { log ->
                                Text(
                                    text = log,
                                    fontFamily = CodeFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = when {
                                        log.startsWith("✓") -> ideColors.readyGreen
                                        log.startsWith("✗") -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Install Section Header
        item {
            Text(
                text = stringResource(R.string.packages_quick_install).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // One-Tap Quick Install Cards
        items(StarterTemplates.quickPackages, key = { it.name }) { pkg ->
            val isInstalled = pkg.name.lowercase() in installedNames
            val isThisInstalling = installingPackage.equals(pkg.name, ignoreCase = true)
            QuickPackageCard(
                pkg = pkg,
                isInstalled = isInstalled,
                isInstalling = isThisInstalling,
                canInstall = canInstall,
                onInstall = { onInstallPackage(pkg.name) }
            )
        }
    }
}

@Composable
private fun QuickPackageCard(
    pkg: QuickPackageInfo,
    isInstalled: Boolean,
    isInstalling: Boolean,
    canInstall: Boolean,
    onInstall: () -> Unit
) {
    val ideColors = LocalIdeColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isInstalled) ideColors.readyGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_pkg_${pkg.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = pkg.name,
                        fontFamily = CodeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = pkg.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = ideColors.cyanAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = pkg.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isInstalled) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ideColors.readyGreen.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = ideColors.readyGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Installed",
                            style = MaterialTheme.typography.labelMedium,
                            color = ideColors.readyGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Button(
                    onClick = onInstall,
                    enabled = canInstall,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.height(40.dp)
                ) {
                    if (isInstalling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Install", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PipLibrariesTab(
    installedPackages: List<InstalledPackage>,
    savedUserPackages: List<String>,
    installingPackage: String?,
    runtimeStatus: RuntimeStatus,
    onUninstallPackage: (String) -> Unit
) {
    val ideColors = LocalIdeColors.current
    var searchQuery by remember { mutableStateOf("") }
    val savedSet = remember(savedUserPackages) { savedUserPackages.map { it.lowercase() }.toSet() }
    val filtered = remember(installedPackages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) installedPackages
        else installedPackages.filter { it.name.lowercase().contains(q) || it.version.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                    }
                }
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.pip_search_hint),
                    fontFamily = CodeFontFamily,
                    fontSize = 13.sp
                )
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pip_libraries_search")
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (installedPackages.isEmpty()) {
                            stringResource(R.string.packages_none_installed)
                        } else {
                            "No installed libraries match \"$searchQuery\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("pip_libraries_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.name }) { pkg ->
                    val isPersisted = pkg.name.lowercase() in savedSet
                    val isCore = pkg.name.equals("micropip", ignoreCase = true) ||
                        pkg.name.equals("packaging", ignoreCase = true)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = pkg.name,
                                        fontFamily = CodeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isPersisted) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ideColors.readyGreen.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "Auto-sync",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ideColors.readyGreen,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "v${pkg.version}",
                                    fontFamily = CodeFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ideColors.cyanAccent
                                )
                            }

                            if (!isCore) {
                                IconButton(
                                    onClick = { onUninstallPackage(pkg.name) },
                                    enabled = runtimeStatus == RuntimeStatus.READY && installingPackage == null,
                                    modifier = Modifier.testTag("uninstall_pkg_${pkg.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_uninstall_package),
                                        tint = MaterialTheme.colorScheme.error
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
