package com.example.pokerdealer.ui

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment

class JoinRequestDialog : DialogFragment() {

    interface Listener {
        fun onApproveRequest()
        fun onDeclineRequest()
    }

    private var listener: Listener? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (context is Listener) {
            listener = context
        } else {
            throw ClassCastException("$context must implement JoinRequestDialog.Listener")
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val playerName = arguments?.getString(ARG_PLAYER_NAME) ?: "Unknown Player"

        return activity?.let {
            val builder = AlertDialog.Builder(it)
            builder.setTitle("Join Request")
                .setMessage("Player '$playerName' wants to join the table.")
                .setPositiveButton("Approve") { _, _ ->
                    listener?.onApproveRequest()
                }
                .setNegativeButton("Reject") { _, _ ->
                    listener?.onDeclineRequest()
                }
            builder.create()
        } ?: throw IllegalStateException("Activity cannot be null")
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    companion object {
        private const val ARG_PLAYER_NAME = "player_name"

        fun newInstance(playerName: String): JoinRequestDialog {
            val args = Bundle().apply {
                putString(ARG_PLAYER_NAME, playerName)
            }
            return JoinRequestDialog().apply {
                arguments = args
                isCancelable = false
            }
        }
    }
}