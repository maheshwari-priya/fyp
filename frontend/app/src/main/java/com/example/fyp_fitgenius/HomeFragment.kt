package com.example.fyp_fitgenius

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.viewpager2.widget.ViewPager2

class HomeFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home, container, false)

        view.findViewById<LinearLayout>(R.id.btnHomeAICoach).setOnClickListener {
            activity?.findViewById<ViewPager2>(R.id.viewPager)?.currentItem = 1
        }

        return view
    }
}
