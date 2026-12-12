package tech.bogomolov.incomingsmsgateway;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Local operator view. No SMS data leaves the device from this screen. */
public class HistoryActivity extends AppCompatActivity {
    private DeliveryJournal journal;
    private EditText search;
    private TextView empty;
    private ArrayAdapter<String> adapter;
    private List<DeliveryJournal.Capture> captures = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        journal = new DeliveryJournal(this);
        setTitle(R.string.history_title);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(R.string.history_search_hint);
        layout.addView(search);

        empty = new TextView(this);
        empty.setPadding(0, pad, 0, pad);
        empty.setText(R.string.history_empty);
        layout.addView(empty);

        ListView list = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        list.setAdapter(adapter);
        layout.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);

        list.setOnItemClickListener((parent, view, position, id) -> showDetails(captures.get(position)));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refresh(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        if (adapter != null) refresh();
    }

    private void refresh() {
        captures = journal.search(search.getText().toString(), 200);
        adapter.clear();
        for (DeliveryJournal.Capture capture : captures) {
            String date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(new Date(capture.observedAt));
            adapter.add(date + "  ·  " + capture.sender + "  ·  " + journal.label(capture.state) + "\n"
                    + capture.body.replace('\n', ' ').substring(0, Math.min(90, capture.body.length())));
        }
        empty.setVisibility(captures.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showDetails(DeliveryJournal.Capture capture) {
        StringBuilder message = new StringBuilder();
        message.append(getString(R.string.history_observed)).append(' ')
                .append(DateFormat.getDateTimeInstance().format(new Date(capture.observedAt)))
                .append("\n").append(getString(R.string.history_sent)).append(' ')
                .append(DateFormat.getDateTimeInstance().format(new Date(capture.sentAt)))
                .append("\nSIM: ").append(capture.sim)
                .append("\nID: ").append(capture.id)
                .append("\n\n").append(capture.body);
        List<String> details = journal.details(capture.id);
        if (details.isEmpty()) {
            message.append("\n\n").append(getString(R.string.history_unmatched));
        } else {
            for (String line : details) message.append("\n\n").append(line);
            message.append("\n\n").append(getString(R.string.history_http_notice));
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(capture.sender)
                .setMessage(message.toString()).setPositiveButton(R.string.btn_close, null);
        List<DeliveryJournal.Delivery> eligible = new ArrayList<>();
        for (DeliveryJournal.Delivery delivery : journal.deliveriesForCapture(capture.id)) {
            if (delivery.canRetry()) eligible.add(delivery);
        }
        if (!eligible.isEmpty()) {
            dialog.setNeutralButton(R.string.history_retry_one, (which, button) -> chooseRetry(eligible));
        }
        dialog.show();
    }

    private void chooseRetry(List<DeliveryJournal.Delivery> eligible) {
        String[] choices = new String[eligible.size()];
        for (int i = 0; i < eligible.size(); i++) {
            DeliveryJournal.Delivery delivery = eligible.get(i);
            choices[i] = delivery.destination + " · " + journal.label(delivery.state);
        }
        new AlertDialog.Builder(this).setTitle(R.string.history_choose_delivery)
                .setItems(choices, (dialog, index) -> confirmRetry(eligible.get(index)))
                .setNegativeButton(R.string.btn_cancel, null).show();
    }

    private void confirmRetry(DeliveryJournal.Delivery delivery) {
        new AlertDialog.Builder(this).setTitle(R.string.history_confirm_retry_title)
                .setMessage(getString(R.string.history_confirm_retry_message, delivery.destination))
                .setPositiveButton(R.string.history_retry_one, (dialog, which) -> {
                    DeliveryRetry.Result result = DeliveryRetry.retry(this, delivery.id);
                    int message;
                    switch (result) {
                        case QUEUED: message = R.string.history_retry_queued; break;
                        case RULE_UNAVAILABLE: message = R.string.history_retry_rule_unavailable; break;
                        case DESTINATION_UNVERIFIED: message = R.string.history_retry_unverified; break;
                        case DESTINATION_CHANGED: message = R.string.history_retry_destination_changed; break;
                        case QUEUE_FAILED: message = R.string.history_retry_queue_failed; break;
                        default: message = R.string.history_retry_not_eligible;
                    }
                    new AlertDialog.Builder(this).setMessage(message)
                            .setPositiveButton(R.string.btn_close, null).show();
                    refresh();
                })
                .setNegativeButton(R.string.btn_cancel, null).show();
    }

    @Override protected void onDestroy() {
        journal.close();
        super.onDestroy();
    }
}
