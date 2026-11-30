package com.attendx.app.student;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.attendx.app.R;
import com.attendx.app.adapters.CheckInAdapter;
import com.attendx.app.adapters.ExcuseAdapter;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Excuse;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Refreshable;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Screen 5 · History: totals from SQL, my excuses (RecyclerView) and my check-ins (ListView).
 * A pending excuse can be taken back here (delete from SQLite).
 */
public class HistoryFragment extends Fragment implements Refreshable {

    private Repo repo;
    private Session session;
    private TextView tvPct, tvLate, tvFocus, tvNoExcuses, tvNoHistory;
    private ListView lvHistory;
    private ExcuseAdapter excuseAdapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        repo = new Repo(requireContext());
        session = new Session(requireContext());
        tvPct = v.findViewById(R.id.tvHistPct);
        tvLate = v.findViewById(R.id.tvHistLate);
        tvFocus = v.findViewById(R.id.tvHistFocus);
        tvNoExcuses = v.findViewById(R.id.tvNoExcuses);
        tvNoHistory = v.findViewById(R.id.tvNoHistory);
        lvHistory = v.findViewById(R.id.lvHistory);

        RecyclerView rv = v.findViewById(R.id.rvExcuses);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        excuseAdapter = new ExcuseAdapter(this::confirmDelete);
        rv.setAdapter(excuseAdapter);
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    @Override
    public void refresh() {
        if (isAdded() && getView() != null) load();
    }

    private void load() {
        String id = session.userId();
        long course = session.courseId();

        // totals (SQL COUNT and AVG)
        tvPct.setText(repo.attendancePercent(id, course) + "%");
        tvLate.setText(String.valueOf(repo.lateCount(id, course)));
        tvFocus.setText(String.valueOf(repo.avgFocusScore(id)));

        // excuses + empty state
        List<Excuse> excuses = repo.excusesFor(id);
        excuseAdapter.setItems(excuses);
        tvNoExcuses.setVisibility(excuses.isEmpty() ? View.VISIBLE : View.GONE);

        // check-ins + empty state
        List<CheckIn> history = repo.history(id, 30);
        lvHistory.setAdapter(new CheckInAdapter(requireContext(), history));
        tvNoHistory.setVisibility(history.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // ask first, then delete the pending excuse
    private void confirmDelete(Excuse e) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.take_back_excuse)
                .setMessage(R.string.take_back_excuse_msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    repo.deleteExcuse(e.id);
                    Toast.makeText(requireContext(), R.string.excuse_deleted, Toast.LENGTH_SHORT).show();
                    load();
                })
                .show();
    }
}
