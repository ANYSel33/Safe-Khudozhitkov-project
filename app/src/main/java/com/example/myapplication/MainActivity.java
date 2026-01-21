package com.example.myapplication;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String CHANNEL_ID = "safe_monitor_channel";
    private static final String PREFS_NAME = "SafeMonitorPrefs";
    private static final String KEY_SAFE_STATE = "safe_state";
    private static final String KEY_HISTORY = "history";
    private static final String DELIMITER = ";;";

    private Switch switchSafeState;
    private TextView tvStatus;
    private Button btnSimulateOpen, btnSimulateClose, btnSendStatus;
    private ImageView ivClearHistory;
    private RecyclerView recyclerView;

    private ArrayList<EventItem> events = new ArrayList<>();
    private EventAdapter adapter;
    private SharedPreferences prefs;
    private int notificationId = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        try {
            initializeViews();
            setupRecyclerView();
            loadSavedData();
            setupListeners();
            createNotificationChannel();
            checkNotificationPermission();
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка инициализации: " + e.getMessage(), Toast.LENGTH_LONG).show();
            e.printStackTrace();
        }
    }

    private void initializeViews() {
        switchSafeState = findViewById(R.id.switchSafeState);
        tvStatus = findViewById(R.id.tvStatus);
        btnSimulateOpen = findViewById(R.id.btnSimulateOpen);
        btnSimulateClose = findViewById(R.id.btnSimulateClose);
        btnSendStatus = findViewById(R.id.btnSendStatus);
        ivClearHistory = findViewById(R.id.ivClearHistory);
        recyclerView = findViewById(R.id.recyclerView);
    }

    private void setupRecyclerView() {
        adapter = new EventAdapter(events);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);
    }

    private void loadSavedData() {
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Загружаем состояние сейфа
        boolean isSafeOpen = prefs.getBoolean(KEY_SAFE_STATE, false);
        switchSafeState.setChecked(isSafeOpen);
        updateStatusDisplay(isSafeOpen);

        // Загружаем историю
        loadHistory();
    }

    private void loadHistory() {
        try {
            String historyString = prefs.getString(KEY_HISTORY, "");
            if (!historyString.isEmpty()) {
                events.clear();
                String[] records = historyString.split(DELIMITER);
                for (String record : records) {
                    if (record != null && !record.trim().isEmpty()) {
                        String[] parts = record.split("\\|");
                        if (parts.length >= 3) {
                            events.add(new EventItem(parts[0], parts[1], parts[2]));
                        }
                    }
                }
                adapter.notifyDataSetChanged();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка загрузки истории", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupListeners() {
        // Переключатель состояния сейфа
        switchSafeState.setOnCheckedChangeListener((buttonView, isChecked) -> {
            saveSafeState(isChecked);
            updateStatusDisplay(isChecked);

            String action = isChecked ? "открыт" : "закрыт";
            String time = getCurrentTime();
            String date = getCurrentDate();

            addEvent("Сейф " + action, time, date);

            showToast("Сейф " + action);

            // Отправляем уведомление
            if (canSendNotifications()) {
                showNotification("Смена состояния", "Сейф был " + action);
            }
        });

        // Кнопка имитации открытия
        btnSimulateOpen.setOnClickListener(v -> {
            simulateEvent("открытие", true);
        });

        // Кнопка имитации закрытия
        btnSimulateClose.setOnClickListener(v -> {
            simulateEvent("закрытие", false);
        });

        // Кнопка отправки статуса
        btnSendStatus.setOnClickListener(v -> {
            String status = switchSafeState.isChecked() ? "ОТКРЫТ" : "ЗАКРЫТ";
            String message = "Текущий статус сейфа: " + status;

            showToast(message);

            if (canSendNotifications()) {
                showNotification("Статус сейфа", message);
            } else {
                showToast("Разрешите уведомления для получения статуса");
            }
        });

        // Очистка истории
        ivClearHistory.setOnClickListener(v -> clearHistory());
    }

    private void simulateEvent(String eventName, boolean shouldOpen) {
        String time = getCurrentTime();
        String date = getCurrentDate();

        addEvent("Имитация: " + eventName, time, date);

        // Меняем состояние только если оно отличается
        if (shouldOpen != switchSafeState.isChecked()) {
            switchSafeState.setChecked(shouldOpen);
        } else {
            // Если состояние уже такое же, просто показываем уведомление
            showToast("Сейф уже " + (shouldOpen ? "открыт" : "закрыт"));

            if (canSendNotifications()) {
                showNotification("Имитация", "Сейф уже " + (shouldOpen ? "открыт" : "закрыт"));
            }
        }
    }

    private void addEvent(String event, String time, String date) {
        try {
            EventItem newEvent = new EventItem(event, time, date);
            events.add(0, newEvent); // Добавляем в начало списка
            adapter.notifyItemInserted(0);
            recyclerView.smoothScrollToPosition(0);

            saveEventToHistory(newEvent);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка добавления события", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveEventToHistory(EventItem event) {
        try {
            String currentHistory = prefs.getString(KEY_HISTORY, "");
            String newRecord = event.getEvent() + "|" + event.getTime() + "|" + event.getDate();

            if (currentHistory != null && !currentHistory.isEmpty()) {
                newRecord = newRecord + DELIMITER + currentHistory;
            }

            prefs.edit().putString(KEY_HISTORY, newRecord).apply();
        } catch (Exception e) {
            // Обработка ошибки
        }
    }

    private void saveSafeState(boolean isOpen) {
        prefs.edit().putBoolean(KEY_SAFE_STATE, isOpen).apply();
    }

    private void updateStatusDisplay(boolean isOpen) {
        try {
            if (isOpen) {
                tvStatus.setText("СТАТУС: ОТКРЫТ");
                tvStatus.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                tvStatus.setBackgroundResource(R.drawable.bg_status_open);
            } else {
                tvStatus.setText("СТАТУС: ЗАКРЫТ");
                tvStatus.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                tvStatus.setBackgroundResource(R.drawable.bg_status_closed);
            }
        } catch (Exception e) {
            // Если ресурсы не найдены, просто меняем текст
            tvStatus.setText(isOpen ? "СТАТУС: ОТКРЫТ" : "СТАТУС: ЗАКРЫТ");
        }
    }

    private void clearHistory() {
        events.clear();
        adapter.notifyDataSetChanged();
        prefs.edit().remove(KEY_HISTORY).apply();
        showToast("История очищена");
    }

    private String getCurrentTime() {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
            return sdf.format(new Date());
        } catch (Exception e) {
            return "00:00:00";
        }
    }

    private String getCurrentDate() {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
            return sdf.format(new Date());
        } catch (Exception e) {
            return "01.01.2024";
        }
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    // Уведомления
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                CharSequence name = "Уведомления о сейфе";
                String description = "Канал для уведомлений о состоянии сейфа";
                int importance = NotificationManager.IMPORTANCE_DEFAULT;

                NotificationChannel channel = new NotificationChannel(CHANNEL_ID, name, importance);
                channel.setDescription(description);

                NotificationManager notificationManager = getSystemService(NotificationManager.class);
                notificationManager.createNotificationChannel(channel);
            } catch (Exception e) {
                // Канал уже создан или ошибка
            }
        }
    }

    private void showNotification(String title, String message) {
        try {
            NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_safe_notification)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true);

            NotificationManagerCompat notificationManager = NotificationManagerCompat.from(this);
            if (notificationManager.areNotificationsEnabled()) {
                notificationManager.notify(notificationId++, builder.build());
            }
        } catch (Exception e) {
            // Ошибка создания уведомления
        }
    }

    private boolean canSendNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(this,
                    Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        return true; // Для версий ниже 13 разрешение не требуется
    }

    private void checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!canSendNotifications()) {
                // Запрашиваем разрешение при первом запуске
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showToast("Уведомления разрешены");
            } else {
                showToast("Уведомления отключены");
            }
        }
    }
}