package com.seanmahaffey.bapops

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.seanmahaffey.bapops.data.VaseActivity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VaseActivityListActivity : AppCompatActivity() {

    private val viewModel: VaseActivityViewModel by viewModels()
    private var currentList: List<VaseActivity> = emptyList()
    private val displayDateFormat = SimpleDateFormat("MM/dd/yyyy", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vase_activity_list)

        val listView = findViewById<ListView>(R.id.vaseActivityListView)

        findViewById<Button>(R.id.addNewButton).setOnClickListener {
            startActivity(Intent(this, VaseActivityEntryActivity::class.java))
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val entry = currentList[position]
            val intent = Intent(this, VaseActivityEntryActivity::class.java)
            intent.putExtra(VaseActivityEntryActivity.EXTRA_VASE_ACTIVITY_ID, entry.id)
            startActivity(intent)
        }

        lifecycleScope.launch {
            viewModel.getAllNewestFirst().collect { list ->
                currentList = list
                val labels = list.map { entry ->
                    val short = entry.delivered - entry.returned
                    "${displayDateFormat.format(Date(entry.date))} — ${entry.location}\n" +
                        "delivered ${entry.delivered}, returned ${entry.returned}, short $short"
                }
                listView.adapter = ArrayAdapter(this@VaseActivityListActivity, android.R.layout.simple_list_item_1, labels)
            }
        }
    }
}
