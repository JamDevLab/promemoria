package de.jamdevlab.promemoria

import android.app.Application
import de.jamdevlab.promemoria.system.Engine
import de.jamdevlab.promemoria.system.Notifier
import de.jamdevlab.promemoria.system.Scheduler
import de.jamdevlab.promemoria.data.Store
import de.jamdevlab.promemoria.system.TodayWidget

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
        Store.onChange = { TodayWidget.refresh(this) }
        // Cheap insurance: whenever the process starts, make sure every next alert is planned.
        Engine.catchUp(this) // a missed alarm (process killed, phone off) is fired once instead of lost
        Scheduler(this).rescheduleAll()
        Engine.resume(this)
    }
}
