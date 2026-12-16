package ru.bysonic.chistytv.core

/**
 * Раздел «Устройство»: все приложения и базовые функции телевизора.
 * Команды те же, что в chistytv.ps1 (pm, am, settings, input). Системные пакеты из [Protect] не трогаем.
 */
class DeviceTools(private val adb: Adb) {

  data class Pkg(val pkg: String, val system: Boolean, val disabled: Boolean) {
    /** Пакет из защитного списка: выключить, очистить или удалить его нельзя */
    val locked: Boolean get() = Protect.isProtected(pkg) || pkg in setOf("android", "com.android.systemui")
  }

  enum class AppAct(val label: String) {
    OPEN("Открыть на ТВ"),
    STOP("Остановить"),
    CLEAR("Очистить данные"),
    DISABLE("Выключить"),
    ENABLE("Включить"),
    UNINSTALL("Удалить"),
    DETAILS("Настройки Android"),
  }

  private val pkgRe = Regex("^[A-Za-z0-9_.]+$")

  /** Все пакеты на телевизоре, с признаками «свой» и «выключен» */
  fun packages(): List<Pkg> {
    val all = TvInfo.parsePackages(adb.shell("pm list packages"))
    val own = TvInfo.parsePackages(adb.shell("pm list packages -3"))
    val off = TvInfo.parsePackages(adb.shell("pm list packages -d"))
    return all.map { Pkg(it, it !in own, it in off) }.sortedBy { it.pkg }
  }

  /** Возвращает короткий итог. Ошибку бросает исключением: её покажет экран. */
  fun appAction(p: Pkg, act: AppAct): String {
    require(pkgRe.matches(p.pkg)) { "Неверное имя пакета" }
    val pkg = p.pkg
    if (p.locked && act in setOf(AppAct.CLEAR, AppAct.DISABLE, AppAct.UNINSTALL)) {
      error("Это системный компонент, трогать его нельзя")
    }
    return when (act) {
      AppAct.OPEN -> {
        val r = adb.shell("monkey -p $pkg -c android.intent.category.LEANBACK_LAUNCHER 1") +
          adb.shell("monkey -p $pkg -c android.intent.category.LAUNCHER 1")
        if (r.contains("No activities found") || r.contains("monkey aborted")) error("У приложения нет экрана запуска")
        "открыто"
      }
      AppAct.STOP -> {
        adb.shell("am force-stop $pkg")
        "остановлено"
      }
      AppAct.CLEAR -> {
        val r = adb.shell("pm clear $pkg")
        if (!r.contains("Success")) error(r.trim().ifEmpty { "не удалось очистить" })
        "данные очищены"
      }
      AppAct.DISABLE -> {
        val r = adb.shell("pm disable-user --user 0 $pkg")
        if (!r.contains("new state") && !r.lowercase().contains("disabled")) error(r.trim().ifEmpty { "не удалось выключить" })
        "выключено"
      }
      AppAct.ENABLE -> {
        val r = adb.shell("pm enable $pkg")
        if (!r.lowercase().contains("enabled")) error(r.trim().ifEmpty { "не удалось включить" })
        "включено"
      }
      AppAct.UNINSTALL -> {
        // Системный пакет удаляем только для своего пользователя: его можно вернуть через «Включить»
        val cmd = if (p.system) "pm uninstall --user 0 $pkg" else "pm uninstall $pkg"
        val r = adb.shell(cmd)
        if (!r.contains("Success")) error(r.trim().ifEmpty { "не удалось удалить" })
        "удалено"
      }
      AppAct.DETAILS -> {
        adb.shell("am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$pkg")
        "открыты настройки приложения на ТВ"
      }
    }
  }

  fun appInfo(pkg: String): List<Pair<String, String>> {
    require(pkgRe.matches(pkg)) { "Неверное имя пакета" }
    val text = adb.shell("dumpsys package $pkg")
    val names = listOf(
      "versionName" to "Версия", "targetSdk" to "Target SDK", "firstInstallTime" to "Установлено",
      "lastUpdateTime" to "Обновлено", "installerPackageName" to "Установщик",
    )
    return names.mapNotNull { (key, label) ->
      Regex("\\s$key=(\\S+)").find(text)?.groupValues?.get(1)?.let { label to it }
    }
  }

  fun screen(on: Boolean) {
    adb.shell("input keyevent ${if (on) 224 else 223}")
  }

  /** Перезагрузка рвёт ADB-соединение: ошибку связи здесь не считаем ошибкой */
  fun reboot() {
    runCatching { adb.shell("reboot") }
  }

  fun trimCache() {
    adb.shell("pm trim-caches 128G")
  }

  fun animationScale(): String = adb.shell("settings get global window_animation_scale").trim()

  fun setAnimations(scale: String) {
    require(scale in setOf("0", "0.5", "1")) { "Неверное значение" }
    adb.shell(
      "settings put global window_animation_scale $scale; " +
        "settings put global transition_animation_scale $scale; " +
        "settings put global animator_duration_scale $scale",
    )
  }

  /** Открыть раздел настроек ТВ по имени действия Android, например android.settings.WIFI_SETTINGS */
  fun openSettings(action: String) {
    require(Regex("^android\\.settings\\.[A-Z_]+$").matches(action)) { "Неизвестный раздел" }
    adb.shell("am start -a $action")
  }
}
