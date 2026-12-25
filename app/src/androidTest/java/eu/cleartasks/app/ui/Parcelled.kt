package eu.cleartasks.app.ui

import android.os.Parcel
import eu.cleartasks.app.R

/** [value] as it comes back after the system has ended the process. */
internal fun parcelled(value: Any): Any {
    val parcel = Parcel.obtain()
    parcel.writeValue(value)
    parcel.setDataPosition(0)
    @Suppress("DEPRECATION")
    val read = parcel.readValue(R::class.java.classLoader)!!
    parcel.recycle()
    return read
}
