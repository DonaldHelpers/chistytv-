package ru.bysonic.chistytv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.bysonic.chistytv.MainViewModel
import ru.bysonic.chistytv.core.DeviceTools
import ru.bysonic.chistytv.ui.theme.C

private enum class AppFilter(val label: String) { ALL("Все"), OWN("Свои"), OFF("Выключенные") }

/** Настройки Android, которые открываются на телевизоре: пульт работает так же, как в штатном меню */
private val settingsLinks = listOf(
  "Wi-Fi" to "android.settings.WIFI_SETTINGS",
  "Экран" to "android.settings.DISPLAY_SETTINGS",
  "Звук" to "android.settings.SOUND_SETTINGS",
  "Приложения" to "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS",
  "Дата и время" to "android.settings.DATE_SETTINGS",
  "Об устройстве" to "android.settings.DEVICE_INFO_SETTINGS",
  "Для разработчиков" to "android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
  "Все настройки" to "android.settings.SETTINGS",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceScreen(vm: MainViewModel) {
  var query by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
  var chosen by remember { mutableStateOf<DeviceTools.Pkg?>(null) }
  var pending by remember { mutableStateOf<Pair<DeviceTools.Pkg, DeviceTools.AppAct>?>(null) }
  var askReboot by remember { mutableStateOf(false) }

  val shown = vm.devicePkgs.filter { p ->
    (query.isBlank() || p.pkg.contains(query.trim(), ignoreCase = true)) &&
      when (filter) {
        AppFilter.ALL -> true
        AppFilter.OWN -> !p.system
        AppFilter.OFF -> p.disabled
      }
  }
  val info = vm.info
  val anim = vm.deviceAnim.toDoubleOrNull()

  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
    TopBar("Устройство", onBack = { vm.back() })
    LazyColumn(
      Modifier.weight(1f).padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item { LogPanel(vm.log, vm.busy) }

      item {
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
          Text(info?.title ?: "Телевизор", style = MaterialTheme.typography.titleMedium, color = C.Text)
          Text(
            "Android ${info?.android ?: "?"} · приложений ${vm.devicePkgs.size} · выключено ${vm.devicePkgs.count { it.disabled }}",
            style = MaterialTheme.typography.bodySmall,
            color = C.TextDim,
          )
        }
      }

      item { SectionTitle("Экран и питание") }
      item {
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Выключить экран", { vm.deviceAct("Выключаю экран") { screen(false) } }, Modifier.weight(1f), Icons.Rounded.PowerSettingsNew, enabled = !vm.busy)
            GhostButton("Включить экран", { vm.deviceAct("Включаю экран") { screen(true) } }, Modifier.weight(1f), enabled = !vm.busy)
          }
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Очистить кэш", { vm.deviceAct("Очищаю кэш приложений") { trimCache() } }, Modifier.weight(1f), Icons.Rounded.CleaningServices, enabled = !vm.busy)
            GhostButton("Перезагрузить", { askReboot = true }, Modifier.weight(1f), Icons.Rounded.Replay, color = C.Warn, enabled = !vm.busy)
          }
        }
      }

      item { SectionTitle("Скорость анимаций") }
      item {
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("0" to "Нет", "0.5" to "Быстрые", "1" to "Обычные").forEach { (value, label) ->
              val on = anim == value.toDouble()
              GhostButton(
                label, { vm.setAnimations(value) }, Modifier.weight(1f),
                color = if (on) C.Ok else C.Text, enabled = !vm.busy,
              )
            }
          }
        }
      }

      item { SectionTitle("Настройки телевизора") }
      item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          settingsLinks.forEach { (label, action) ->
            GhostButton(label, { vm.deviceAct("Открываю: $label") { openSettings(action) } }, enabled = !vm.busy)
          }
        }
      }

      item { SectionTitle("Приложения · ${shown.size} из ${vm.devicePkgs.size}") }
      item {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          placeholder = { Text("Поиск по названию пакета") },
          leadingIcon = { Icon(Icons.Rounded.Search, null) },
        )
      }
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AppFilter.entries.forEach { f ->
            GhostButton(f.label, { filter = f }, color = if (filter == f) C.Teal else C.Text)
          }
        }
      }
      item {
        GhostButton("Обновить список", { vm.reloadDevicePkgs() }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh, enabled = !vm.busy)
      }
      items(shown, key = { it.pkg }) { p ->
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(14.dp), onClick = { chosen = p }) {
          Text(p.pkg, style = MaterialTheme.typography.bodyLarge, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!p.system) Chip("свой", C.Sky)
            if (p.disabled) Chip("выключено", C.Warn)
            if (p.locked) Chip("защищено", C.TextDim)
          }
        }
      }
      item { Spacer(Modifier.height(16.dp)) }
    }
  }

  // Действия с приложением
  chosen?.let { p ->
    AlertDialog(
      onDismissRequest = { chosen = null },
      title = { Text(p.pkg, style = MaterialTheme.typography.titleMedium) },
      text = {
        Column {
          val acts = mutableListOf(DeviceTools.AppAct.OPEN, DeviceTools.AppAct.STOP)
          if (p.disabled) acts += DeviceTools.AppAct.ENABLE else if (!p.locked) acts += DeviceTools.AppAct.DISABLE
          if (!p.locked) {
            acts += DeviceTools.AppAct.CLEAR
            acts += DeviceTools.AppAct.UNINSTALL
          }
          acts += DeviceTools.AppAct.DETAILS
          acts.forEach { act ->
            val destructive = act == DeviceTools.AppAct.UNINSTALL || act == DeviceTools.AppAct.CLEAR
            TextButton(onClick = {
              chosen = null
              if (destructive) pending = p to act else vm.appAct(p, act)
            }) {
              Text(act.label, color = if (act == DeviceTools.AppAct.UNINSTALL) C.Fail else C.Text)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { chosen = null }) { Text("Закрыть") } },
    )
  }

  // Подтверждение очистки и удаления
  pending?.let { (p, act) ->
    val uninstall = act == DeviceTools.AppAct.UNINSTALL
    AlertDialog(
      onDismissRequest = { pending = null },
      title = { Text(if (uninstall) "Удалить приложение?" else "Очистить данные?") },
      text = {
        Text(
          if (uninstall) "${p.pkg}\nПриложение и его данные пропадут. Системное можно вернуть кнопкой «Включить»."
          else "${p.pkg}\nНастройки и вход в аккаунт в приложении пропадут."
        )
      },
      confirmButton = {
        TextButton(onClick = {
          pending = null
          vm.appAct(p, act)
        }) { Text(if (uninstall) "Удалить" else "Очистить", color = C.Fail) }
      },
      dismissButton = { TextButton(onClick = { pending = null }) { Text("Отмена") } },
    )
  }

  // Перезагрузка телевизора
  if (askReboot) {
    AlertDialog(
      onDismissRequest = { askReboot = false },
      title = { Text("Перезагрузить телевизор?") },
      text = { Text("Связь прервётся. Подключиться снова можно будет через минуту.") },
      confirmButton = {
        TextButton(onClick = {
          askReboot = false
          vm.deviceAct("Перезагружаю телевизор") { reboot() }
        }) { Text("Перезагрузить", color = C.Warn) }
      },
      dismissButton = { TextButton(onClick = { askReboot = false }) { Text("Отмена") } },
    )
  }
}
