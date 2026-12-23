package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityAiChatBinding;
import com.greensteps.mobile.databinding.ItemChatMessageBinding;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AiChatActivity extends AppCompatActivity {

    static class ChatTurn {
        final String role;
        final String text;

        ChatTurn(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    private ActivityAiChatBinding binding;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAiChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        Panel panel = new Panel(this, binding, () -> {});
        String prompt = getIntent().getStringExtra("initialPrompt");
        if (savedInstanceState == null && prompt != null && !prompt.isEmpty()) {
            binding.etChatInput.setText(prompt);
            panel.sendMessage();
        }
    }

    static final class Panel {
        private final AppCompatActivity host;
        private final ActivityAiChatBinding binding;
        private final Runnable onSend;
        private boolean disposed;
        private Call<ItineraryModels.AiChatResponse> inFlight;
        private ChatTurn failed;
    private final List<ChatTurn> messages = new ArrayList<>();
    private final List<Map<String, String>> history = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;


        Panel(AppCompatActivity host, ActivityAiChatBinding binding, Runnable onSend) {
            this.host = host;
            this.binding = binding;
            this.onSend = onSend;
        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemChatMessageBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                ChatTurn t = messages.get(position);
                boolean isUser = !"assistant".equals(t.role);
                holder.b.chatRowRoot.setGravity(isUser ? Gravity.END : Gravity.START);
                holder.b.bubbleContainer.setBackgroundResource(isUser ? R.drawable.bg_chat_user : R.drawable.bg_chat_ai);
                holder.b.tvChatSender.setText("failed".equals(t.role) ? host.getString(R.string.chat_unsent) : isUser ? "Bạn" : "Trợ lý GreenSteps AI");
                holder.b.tvChatSender.setTextColor(ContextCompat.getColor(
                        host, isUser ? R.color.gs_accent_mint_bg : R.color.gs_primary));
                holder.b.tvChatText.setText(t.text);
                holder.b.retryMessage.setVisibility(t == failed ? android.view.View.VISIBLE : android.view.View.GONE);
                holder.b.retryMessage.setOnClickListener(v -> {
                    if (disposed || t != failed || !binding.btnSendChat.isEnabled()) return;
                    failed = null;
                    messages.remove(messages.size() - 1);
                    adapter.notifyItemRemoved(messages.size());
                    send(t.text, true);
                });
                holder.b.tvChatText.setTextColor(ContextCompat.getColor(
                        host, isUser ? R.color.gs_white : R.color.gs_text_primary));
            }

            @Override
            public int getItemCount() {
                return messages.size();
            }
        };

        binding.rvChat.setLayoutManager(new LinearLayoutManager(host));
        binding.rvChat.setAdapter(adapter);

        configureTrip();
        binding.editJourney.setOnClickListener(v -> showBuilder(binding.tripBuilder.getVisibility() != android.view.View.VISIBLE));
        binding.etChatInput.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEND) return false;
            if (binding.btnSendChat.isEnabled()) sendMessage();
            return true;
        });
        binding.btnSendChat.setOnClickListener(v -> sendMessage());

        }
        void dispose() { disposed = true; if (inFlight != null) inFlight.cancel(); }
        boolean hasMessages() { return !messages.isEmpty(); }

    private void showBuilder(boolean edit) {
        boolean switching = edit != (binding.tripBuilder.getVisibility() == android.view.View.VISIBLE);
        binding.tripBuilder.setVisibility(edit ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.prompts.setVisibility(edit ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.rvChat.setVisibility(edit ? android.view.View.GONE : android.view.View.VISIBLE);
        binding.editJourney.setVisibility(hasMessages() ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.editJourney.setText(edit ? R.string.back_chat : R.string.change_trip);
        if (switching) Motion.rise(edit ? binding.tripBuilder : binding.rvChat);
        if (edit) androidx.core.view.WindowCompat.getInsetsController(host.getWindow(), binding.getRoot())
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
    }

    private String customPlace;
    private String destination() { return place < 0 ? customPlace : destinations[place]; }

    void suggestDestination(String name) {
        if (name == null || name.trim().isEmpty() || disposed) return;
        if (hasMessages()) showBuilder(true);
        customPlace = name.trim();
        place = java.util.Arrays.asList(destinations).indexOf(customPlace);
        refreshTrip();
        binding.tripStrip.post(() -> {
            if (disposed || place < 0) return;
            android.view.ViewGroup row = (android.view.ViewGroup) binding.tripStrip.getChildAt(0);
            binding.tripStrip.scrollTo(row.getChildAt(place).getLeft(), 0);
        });
    }

    private int place, days = 2, preference;
    private final String[] destinations = {"Đà Lạt", "Hội An", "Phú Yên", "Đà Nẵng"};
    private final String[] styles = {"Đi bộ và xe đạp", "Ẩm thực địa phương", "Thiên nhiên", "Nghỉ dưỡng", "Văn hóa và lịch sử"};
    private String generated = "";
    private boolean estimating;

    private void configureTrip() {
        int[] photos = {R.drawable.gs_dalat, R.drawable.gs_hoian, R.drawable.gs_coast, R.drawable.gs_danang};
        android.widget.ImageView[] images = {binding.tripPhoto0, binding.tripPhoto1, binding.tripPhoto2, binding.tripPhoto3};
        android.widget.TextView[] labels = {binding.tripLabel0, binding.tripLabel1, binding.tripLabel2, binding.tripLabel3};
        for (int i = 0; i < photos.length; i++) {
            final int choice = i;
            labels[i].setText(destinations[i]);
            com.bumptech.glide.Glide.with(host).load(photos[i]).centerCrop().into(images[i]);
            android.view.View card = (android.view.View) images[i].getParent();
            card.setClipToOutline(true);
            card.setOnClickListener(v -> {
                place = choice;
                refreshTrip();
                binding.tripStrip.smoothScrollTo(Math.max(0, v.getLeft() - (binding.tripStrip.getWidth() - v.getWidth()) / 2), 0);
            });
        }
        binding.tripDestination.setOnClickListener(v -> {
            android.widget.EditText input = new android.widget.EditText(host);
            input.setSingleLine();
            input.setText(destination());
            input.selectAll();
            input.setHint(R.string.trip_set_destination);
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                    .setTitle(R.string.trip_set_destination).setView(input)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> suggestDestination(input.getText().toString())).show();
        });
        binding.fewerDays.setOnClickListener(v -> { if (days > 1) days--; refreshTrip(); });
        binding.moreDays.setOnClickListener(v -> { if (days < 30) days++; refreshTrip(); });
        binding.tripStyle.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                .setTitle("Bạn thích trải nghiệm nào?")
                .setSingleChoiceItems(styles, preference, (dialog, chosen) -> {
                    dialog.dismiss();
                    preference = chosen;
                    refreshTrip();
                }).show());
        binding.askBudget.setOnClickListener(v -> draft(true));
        binding.askTrip.setOnClickListener(v -> draft(false));
        refreshTrip();
    }

    private void refreshTrip() {
        android.view.View[] checks = {binding.tripCheck0, binding.tripCheck1, binding.tripCheck2, binding.tripCheck3};
        for (int i = 0; i < checks.length; i++) {
            android.view.View tile = (android.view.View) checks[i].getParent();
            if (tile.isSelected() != (place == i)) {
                float alpha = place == i ? 1f : .70f;
                if (Motion.enabled()) tile.animate().alpha(alpha).setDuration(180).start();
                else tile.setAlpha(alpha);
            } else if (!tile.isSelected() && !tile.isLaidOut()) tile.setAlpha(.70f);
            checks[i].setVisibility(i == place ? android.view.View.VISIBLE : android.view.View.GONE);
            ((android.view.View)checks[i].getParent()).setSelected(i == place);
        }
        binding.tripDestination.setText(host.getString(R.string.trip_where, destination()));
        binding.duration.setText(host.getString(R.string.trip_days, days));
        binding.tripStyle.setText(host.getString(R.string.trip_preference, styles[preference]));
        binding.fewerDays.setEnabled(days > 1);
        binding.moreDays.setEnabled(days < 30);
        binding.fewerDays.setAlpha(days > 1 ? 1f : .4f);
        binding.moreDays.setAlpha(days < 30 ? 1f : .4f);
        if (!generated.isEmpty() && generated.contentEquals(binding.etChatInput.getText())) draft(estimating);
    }

    private void draft(boolean cost) {
        String text = (cost ? "Ước tính chi phí mỗi người đi " : "Lên lịch trình xanh ở ")
                + destination() + " trong " + days + " ngày, ưu tiên " + styles[preference].toLowerCase(java.util.Locale.ROOT) + ".";
        Runnable apply = () -> {
            estimating = cost;
            generated = text;
            fillPrompt(text);
        };
        if (binding.etChatInput.length() == 0 || generated.contentEquals(binding.etChatInput.getText())) apply.run();
        else new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                .setTitle("Thay bản nháp hiện tại?").setMessage(text)
                .setNegativeButton("Giữ bản nháp", null).setPositiveButton("Thay thế", (d, i) -> apply.run()).show();
    }

    private void fillPrompt(String text) {
        binding.etChatInput.setText(text);
        binding.etChatInput.requestFocus();
        binding.etChatInput.setSelection(text.length());
    }

    private void sendMessage() {
        String text = binding.etChatInput.getText() == null ? "" : binding.etChatInput.getText().toString().trim();
        if (text.isEmpty() || !binding.btnSendChat.isEnabled()) return;
        onSend.run();
        if (failed != null) {
            if (failed.text.equals(text)) {
                messages.remove(messages.size() - 1);
                adapter.notifyItemRemoved(messages.size());
            }
            else adapter.notifyItemChanged(messages.size() - 1);
            failed = null;
        }
        send(text, false);
    }

    private void send(String text, boolean retry) {
        List<Map<String, String>> previous = new ArrayList<>(history);

        if (!retry || text.equals(binding.etChatInput.getText().toString().trim())) binding.etChatInput.setText("");
        messages.add(new ChatTurn("user", text));
        Map<String, String> userHist = new HashMap<>();
        userHist.put("role", "user");
        userHist.put("content", text);
        history.add(userHist);

        adapter.notifyItemInserted(messages.size() - 1);
        binding.rvChat.scrollToPosition(messages.size() - 1);
        binding.btnSendChat.setEnabled(false);
        if (Motion.enabled() && binding.guide.isShown()) android.animation.ObjectAnimator.ofFloat(binding.guide, "rotation", 0f, -8f, 6f, 0f)
                .setDuration(450).start();
        binding.aiStatus.setVisibility(android.view.View.VISIBLE);
        showBuilder(false);

        inFlight = ApiClient.get(host).chatAi(new ItineraryModels.AiChatRequest(text, previous));
        inFlight.enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<ItineraryModels.AiChatResponse> call,
                                           @NonNull Response<ItineraryModels.AiChatResponse> response) {
                        if (disposed || host.isDestroyed() || host.isFinishing()) return;
                        binding.aiStatus.setVisibility(android.view.View.GONE);
                        binding.btnSendChat.setEnabled(true);
                        if (!response.isSuccessful() || response.body() == null) {
                            onFailure(call, new java.io.IOException("Chat unavailable"));
                            return;
                        }
                        var answer = response.body();
                        if (android.text.TextUtils.isEmpty(answer.reply) && android.text.TextUtils.isEmpty(answer.answer)
                                && (!answer.success || android.text.TextUtils.isEmpty(answer.message))) {
                            onFailure(call, new java.io.IOException("Empty reply"));
                            return;
                        }
                        String reply = answer.getBestReply();
                        messages.add(new ChatTurn("assistant", reply));
                        Map<String, String> botHist = new HashMap<>();
                        botHist.put("role", "assistant");
                        botHist.put("content", reply);
                        history.add(botHist);
                        adapter.notifyItemInserted(messages.size() - 1);
                        binding.rvChat.scrollToPosition(messages.size() - 1);
                    }

                    @Override
                    public void onFailure(@NonNull Call<ItineraryModels.AiChatResponse> call, @NonNull Throwable t) {
                        if (disposed || host.isDestroyed() || host.isFinishing()) return;
                        binding.aiStatus.setVisibility(android.view.View.GONE);
                        binding.btnSendChat.setEnabled(true);
                        history.remove(history.size() - 1);
                        failed = new ChatTurn("failed", text);
                        messages.set(messages.size() - 1, failed);
                        adapter.notifyItemChanged(messages.size() - 1);
                        binding.rvChat.scrollToPosition(messages.size() - 1);
                    }
                });
    }


    }
    static class VH extends RecyclerView.ViewHolder {
        final ItemChatMessageBinding b;

        VH(ItemChatMessageBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
