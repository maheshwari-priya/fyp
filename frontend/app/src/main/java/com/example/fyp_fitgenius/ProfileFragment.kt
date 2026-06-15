package com.example.fyp_fitgenius

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment

class ProfileFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_profile, container, false)

        view.findViewById<LinearLayout>(R.id.btnStats).setOnClickListener {
            Toast.makeText(context, "Opening Stats...", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<LinearLayout>(R.id.btnSettings).setOnClickListener {
            Toast.makeText(context, "Opening Settings...", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<LinearLayout>(R.id.btnNotifications).setOnClickListener {
            Toast.makeText(context, "Opening Notifications...", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<LinearLayout>(R.id.btnConnectedDevices).setOnClickListener {
            Toast.makeText(context, "Opening Connected Devices...", Toast.LENGTH_SHORT).show()
        }

        return view
    }
}
