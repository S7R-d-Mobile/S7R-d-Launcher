package com.s7rd.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.s7rd.launcher.AppEntry
import com.s7rd.launcher.LauncherViewModel
import com.s7rd.launcher.Settings

@Composable
fun FolderTile(name: String, apps: List<AppEntry>, s: Settings, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(s.iconSize.dp).clip(s.iconShape.shape()).background(Glass).border(1.dp, Purple.copy(alpha = 0.5f), s.iconShape.shape()).padding(5.dp),
        ) {
            Column(verticalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxSize()) {
                apps.take(4).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        row.forEach { AppIconImage(it, s, (s.iconSize - 14) / 2) }
                    }
                }
            }
        }
        if (s.showLabels) {
            Spacer(Modifier.height(4.dp))
            Text(name, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.width((s.iconSize + 22).dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderDialog(
    name: String, apps: List<AppEntry>, s: Settings, vm: LauncherViewModel,
    onDismiss: () -> Unit, onLaunch: (AppEntry) -> Unit, onRemove: (AppEntry) -> Unit,
    onRename: (String) -> Unit, onDelete: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xF21A0E2B),
        title = {
            if (editing) OutlinedTextField(newName, { newName = it }, singleLine = true, label = { Text("Folder name") })
            else Text(name, modifier = Modifier.clickable { editing = true })
        },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                apps.forEach { app ->
                    AppTile(app, s, true, { onLaunch(app) }, vm = vm) { close ->
                        DropdownMenuItem(text = { Text("Remove from folder") }, onClick = { close(); onRemove(app) })
                        DropdownMenuItem(text = { Text("App info") }, onClick = { close(); vm.repo.openAppInfo(app) })
                    }
                }
            }
        },
        confirmButton = {
            if (editing) TextButton(onClick = { onRename(newName); editing = false }) { Text("Save") }
            else TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            Row {
                if (!editing) TextButton(onClick = { editing = true }) { Text("Rename") }
                TextButton(onClick = onDelete) { Text("Delete folder") }
            }
        },
    )
}

/** "Add to folder" picker used from the app drawer. */
@Composable
fun AddToFolderDialog(app: AppEntry, vm: LauncherViewModel, onDismiss: () -> Unit) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${app.label} to folder") },
        text = {
            Column {
                vm.folderList().forEach { f ->
                    TextButton(onClick = { vm.addToFolder(app, f.id); onDismiss() }) { Text("📁 ${f.name}") }
                }
                OutlinedTextField(newName, { newName = it }, singleLine = true, label = { Text("New folder name") })
            }
        },
        confirmButton = { TextButton(onClick = { vm.addToFolder(app, null, newName.ifBlank { "Folder" }); onDismiss() }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
