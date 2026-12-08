package io.github.ghostedlol.ultilauncher.shell

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Gives Compose screens and the activity access to the singleton [ShellController]. */
@HiltViewModel
class ShellViewModel @Inject constructor(val shell: ShellController) : ViewModel()
