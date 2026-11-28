package com.nyakang.nyaterm.ui.files

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.nyakang.nyaterm.NyaTermApplication

/** The Application owns connections and transfers across Activity/ViewModel destruction. */
class FilesViewModel(application: Application) : AndroidViewModel(application) {
    internal val workspace = (application as NyaTermApplication).filesWorkspace
}
