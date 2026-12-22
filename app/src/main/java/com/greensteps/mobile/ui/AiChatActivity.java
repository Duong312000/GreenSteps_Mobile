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
                boolean isUser = "user".equals(t.role);
                holder.b.chatRowRoot.setGravity(isUser ? Gravity.END : Gravity.START);
                holder.b.bubbleContainer.setBackgroundResource(isUser ? R.drawable.bg_chat_user : R.drawable.bg_chat_ai);
                holder.b.tvChatSender.setText(isUser ? "Bạn" : "Trợ lý GreenSteps AI");
                holder.b.tvChatSender.setTextColor(ContextCompat.getColor(
                        host, isUser ? R.color.gs_accent_mint_bg : R.color.gs_primary));
                holder.b.tvChatText.setText(t.text);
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

        binding.askBudget.setOnClickListener(v -> fillPrompt("Ước tính chi phí cho hai người đi Đà Lạt 3 ngày"));
        binding.askTrip.setOnClickListener(v -> fillPrompt("Lên lịch trình Hội An 2 ngày, ưu tiên đi bộ và xe đạp"));
        binding.etChatInput.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEND) return false;
            if (binding.btnSendChat.isEnabled()) sendMessage();
            return true;
        });
        binding.btnSendChat.setOnClickListener(v -> sendMessage());

        }
        void dispose() { disposed = true; }
        boolean hasMessages() { return !messages.isEmpty(); }

    private void fillPrompt(String text) {
        binding.etChatInput.setText(text);
        binding.etChatInput.requestFocus();
        binding.etChatInput.setSelection(text.length());
    }

    private void sendMessage() {
        String text = binding.etChatInput.getText() == null ? "" : binding.etChatInput.getText().toString().trim();
        if (text.isEmpty() || !binding.btnSendChat.isEnabled()) return;
        onSend.run();
        List<Map<String, String>> previous = new ArrayList<>(history);

        binding.etChatInput.setText("");
        messages.add(new ChatTurn("user", text));
        Map<String, String> userHist = new HashMap<>();
        userHist.put("role", "user");
        userHist.put("content", text);
        history.add(userHist);

        adapter.notifyItemInserted(messages.size() - 1);
        binding.rvChat.scrollToPosition(messages.size() - 1);
        binding.btnSendChat.setEnabled(false);
        android.animation.ObjectAnimator.ofFloat(binding.guide, "rotation", 0f, -8f, 6f, 0f)
                .setDuration(450).start();
        binding.aiStatus.setVisibility(android.view.View.VISIBLE);
        binding.prompts.setVisibility(android.view.View.GONE);

        ApiClient.get(host).chatAi(new ItineraryModels.AiChatRequest(text, previous))
                .enqueue(new Callback<>() {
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
                        String reply = response.body().getBestReply();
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
                        if (binding.etChatInput.length() == 0) fillPrompt(text);
                        history.remove(history.size() - 1);
                        messages.add(new ChatTurn("assistant", "Không kết nối được. Hãy kiểm tra mạng và gửi lại."));
                        adapter.notifyItemInserted(messages.size() - 1);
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
