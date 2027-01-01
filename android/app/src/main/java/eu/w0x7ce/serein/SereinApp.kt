package eu.w0x7ce.serein

import android.app.Application
import eu.w0x7ce.serein.core.ProcessEngineManager
import eu.w0x7ce.serein.data.SereinRepository

class SereinApp : Application() {

    lateinit var repository: SereinRepository
        private set

    lateinit var engineManager: ProcessEngineManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = SereinRepository(applicationContext)
        engineManager = ProcessEngineManager(applicationContext)
    }
}
