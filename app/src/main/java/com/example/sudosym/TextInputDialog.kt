package com.example.sudosym

import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.example.sudosym.databinding.DialogTextInputBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal fun AppCompatActivity.showTextInputDialog(
    title: Int,
    hint: Int,
    action: Int,
    onSubmit: (String) -> Unit
) {
    val binding = DialogTextInputBinding.inflate(layoutInflater)
    binding.root.hint = getString(hint)
    val dialog = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setView(binding.root)
        .setPositiveButton(action) { _, _ -> onSubmit(binding.input.text.toString().trim()) }
        .setNegativeButton(R.string.cancel, null)
        .show()

    val confirm = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
    confirm.isEnabled = false
    binding.input.doAfterTextChanged { confirm.isEnabled = !it.isNullOrBlank() }
}
