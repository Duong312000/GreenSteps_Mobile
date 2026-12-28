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
import com.greensteps.mobile.data.model.CatalogItem;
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
        boolean replyExpanded;
        ItineraryModels.AiChatResponse answer;
        String placeQuery, placeDestination;
        StopDraft stopDraft;

        ChatTurn(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    private ActivityAiChatBinding binding;
    private Panel panel;
    private TripCompanionPanel companion;
    @Override protected void onResume() {
        super.onResume();
        if(companion!=null){companion.resume();return;}
        if (panel != null) panel.refreshLatestDraft();
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if(getIntent().getBooleanExtra(TripCompanionPanel.MODE,false)){companion=new TripCompanionPanel(this);return;}
        binding = ActivityAiChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        panel = new Panel(this, binding, () -> {});
        String prompt = getIntent().getStringExtra("initialPrompt");
        if (savedInstanceState == null && prompt != null && !prompt.isEmpty()) {
            binding.etChatInput.setText(prompt);
            panel.sendMessage();
        }
    }

    @Override protected void onPause(){if(companion!=null)companion.pause();super.onPause();}
    @Override protected void onDestroy(){if(companion!=null)companion.dispose();super.onDestroy();}
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
        if(companion!=null&&companion.voiceResult(requestCode,resultCode,data))return;
        super.onActivityResult(requestCode,resultCode,data);
    }
    static final class Panel {
        private final AppCompatActivity host;
        private final ActivityAiChatBinding binding;
        private final Runnable onSend;
        private boolean disposed;
        private Call<ItineraryModels.AiChatResponse> inFlight;
        private ChatTurn failed;
        private Call<List<CatalogItem>> matchingTours;
        Runnable onRestart;
        private String threadPlace;
        private String placeDraft, placeDestination;
        private String sessionId = java.util.UUID.randomUUID().toString();
        private ItineraryModels.Plan activePlan;
        private List<ItineraryModels.Trip> currentTours;
        java.util.function.Consumer<ItineraryModels.Plan> savePlan;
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
                String displayed = t.text;
                if (t.answer != null && t.answer.tours != null && !t.answer.tours.isEmpty()
                        && t.text.contains("•") && t.text.contains("nhấp vào từng hành trình")) {
                    displayed = t.text.substring(0, t.text.indexOf("•")).trim();
                }
                holder.b.tvChatText.setText(displayed);
                new AssistantCards(host,holder.b.replyActions).render(t.answer, t.placeQuery, t.stopDraft,
                        question -> offerDraft(question, t.placeDestination), savePlan,
                        question -> offerDraft(question, null));
                if(t.answer!=null&&!"lookup_booking".equals(t.answer.action)&&!"resend_ticket".equals(t.answer.action))AppActionRouter.render(host,holder.b.replyActions,t.answer,null,0,null);
                AgentReplyUi.bind(holder.b.tvChatText,holder.b.replyActions,!isUser,t.replyExpanded,value->t.replyExpanded=value);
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
        refreshLatestDraft();
        binding.quickExplore.setOnClickListener(v -> offerDraft("Gợi ý cho tôi một điểm đến phù hợp.",null));
        binding.quickBudget.setOnClickListener(v -> offerDraft("Giúp tôi tính ngân sách cho chuyến đi.",null));
        binding.quickTrips.setOnClickListener(v -> offerDraft("Mở chuyến đi của tôi",null));
        showBuilder(false);
        binding.newChat.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                .setTitle("Bắt đầu chat mới?")
                .setMessage("Đoạn chat hiện tại sẽ đóng. Các lựa chọn chuyến đi, bản nháp chưa gửi và lịch đã lưu vẫn được giữ.")
                .setNegativeButton("Ở lại", null)
                .setPositiveButton("Chat mới", (d, i) -> {
                    if (disposed) return;
                    resetContext();
                    messages.clear();
                    adapter.notifyDataSetChanged();
                    failed = null;
                    binding.aiStatus.setVisibility(android.view.View.GONE);
                    binding.btnSendChat.setEnabled(true);
                    showBuilder(false);
                    binding.tripBuilder.scrollTo(0,0);
                    if (onRestart != null) onRestart.run();
                }).show());
        binding.editJourney.setOnClickListener(v -> showBuilder(binding.tripBuilder.getVisibility() != android.view.View.VISIBLE));
        binding.etChatInput.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEND) return false;
            if (binding.btnSendChat.isEnabled()) sendMessage();
            return true;
        });
        binding.btnSendChat.setOnClickListener(v -> sendMessage());

        }
        void refreshLatestDraft() {
            if (disposed) return;
            var store = new com.greensteps.mobile.data.local.LocalTourDraftStore(host);
            var list = store.list();
            binding.continueLastDraft.setVisibility(list.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
            if (list.isEmpty()) { binding.continueLastDraft.setOnClickListener(null); return; }
            var draft = list.get(0);
            String prefix="TIẾP TỤC CHUYẾN ĐI";
            android.text.SpannableString recentText=new android.text.SpannableString(prefix+"\n"+draft.title+" · "+draft.days+" ngày");
            recentText.setSpan(new android.text.style.RelativeSizeSpan(.82f),0,prefix.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            recentText.setSpan(new android.text.style.ForegroundColorSpan(androidx.core.content.ContextCompat.getColor(host,R.color.gs_text_secondary)),0,prefix.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            binding.continueLastDraft.setText(recentText);
            binding.continueLastDraft.setOnClickListener(v -> {
                if (store.load(draft.id) == null) { refreshLatestDraft(); return; }
                host.startActivity(new android.content.Intent(host,ScheduleEditorActivity.class)
                        .putExtra("id",draft.id).putExtra("title",draft.title).putExtra("local_draft",true)
                        .putExtra("source_tour_id",store.sourceTourFor(draft.id)));
            });
        }
        void dispose() { disposed = true; if (matchingTours != null) matchingTours.cancel(); if (inFlight != null) inFlight.cancel(); }
        boolean hasMessages() { return !messages.isEmpty(); }

    private void showBuilder(boolean edit) {
        boolean switching = edit != (binding.tripBuilder.getVisibility() == android.view.View.VISIBLE);
        binding.tripBuilder.setVisibility(edit ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.prompts.setVisibility(edit ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.rvChat.setVisibility(!edit && hasMessages() ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.chatWelcome.setVisibility(!edit && !hasMessages() ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.chatTools.setVisibility(android.view.View.VISIBLE);
        binding.newChat.setVisibility(hasMessages() ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.editJourney.setText(edit ? "Trò chuyện" : "Lập lịch trình");
        if (switching) {
            // Do not fade the whole chat controls: late frames otherwise make them look disabled.
            android.view.View visible=edit ? binding.tripBuilder : hasMessages() ? binding.rvChat : binding.chatWelcome;
            visible.animate().cancel();visible.setAlpha(1f);visible.setTranslationY(0f);
        }
        if (edit) androidx.core.view.WindowCompat.getInsetsController(host.getWindow(), binding.getRoot())
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
    }

    private String customPlace;
    private String plannedStop;
    private String chosenPlace;

    void suggestStop(String name, String json) {
        if (disposed || name == null || name.trim().isEmpty()) return;
        plannedStop = name.trim();
        chosenPlace = json;
        draft(false);
    }

    void suggestMeal(String name, String json) {
        if (disposed || name == null || name.trim().isEmpty()) return;
        binding.tripStyles.check(binding.tripStyles.getChildAt(1).getId());
        plannedStop = name.trim();
        chosenPlace = json;
        draft(false);
    }
    int tripDays() { return days; }
    String destination() { return place < 0 ? customPlace : destinations[place]; }

    void suggestDestination(String name) {
        if (name == null || name.trim().isEmpty() || disposed) return;
        showBuilder(true);
        plannedStop = null;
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
                if (place != choice) plannedStop = null;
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
        binding.tripStyles.setSingleSelection(true);
        binding.tripStyles.setSelectionRequired(true);
        String[] styleLabels = {"Đi bộ, xe đạp", "Ẩm thực", "Thiên nhiên", "Nghỉ dưỡng", "Văn hóa"};
        for (int i = 0; i < styles.length; i++) {
            int index = i;
            var chip = new com.google.android.material.chip.Chip(host);
            chip.setId(android.view.View.generateViewId());
            chip.setCheckable(true);
            chip.setText(styleLabels[i]);
            chip.setContentDescription(styles[i]);
            chip.setEnsureMinTouchTargetSize(true);
            binding.tripStyles.addView(chip);
            chip.setChecked(i == preference);
            chip.setOnCheckedChangeListener((button, selected) -> {
                if (selected) {

                    preference = index;
                    refreshTrip();
                }
            });
        }
        binding.askBudget.setOnClickListener(v -> draft(true));
        binding.askTrip.setOnClickListener(v -> draft(false));
        refreshTrip();
    }

    private void refreshTrip() {
        android.view.View[] checks = {binding.tripCheck0, binding.tripCheck1, binding.tripCheck2, binding.tripCheck3};
        for (int i = 0; i < checks.length; i++) {
            android.view.View tile = (android.view.View) checks[i].getParent();
            tile.animate().cancel();tile.setAlpha(1f);
            checks[i].setVisibility(i == place ? android.view.View.VISIBLE : android.view.View.GONE);
            ((android.view.View)checks[i].getParent()).setSelected(i == place);
        }
        binding.tripDestination.setText(host.getString(R.string.trip_where, destination()));
        binding.duration.setText(host.getString(R.string.trip_days, days));
        binding.fewerDays.setEnabled(days > 1);
        binding.moreDays.setEnabled(days < 30);
        binding.fewerDays.setAlpha(days > 1 ? 1f : .4f);
        binding.moreDays.setAlpha(days < 30 ? 1f : .4f);
        if (!generated.isEmpty() && generated.contentEquals(binding.etChatInput.getText())) draft(estimating);
    }

    private void draft(boolean cost) {
        String text = (cost ? "Ước tính chi phí mỗi người đi " : "Lên lịch trình xanh ở ")
                + destination() + " trong " + days + " ngày, ưu tiên " + styles[preference].toLowerCase(java.util.Locale.ROOT) + "."
                + (plannedStop == null ? "" : " Ghé " + plannedStop + ".");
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

    private void offerDraft(String question, String city) {
        if (disposed || host.isFinishing() || host.isDestroyed()) return;
        Runnable apply = () -> {
            placeDestination = city;
            placeDraft = city == null ? null : "Tôi ở " + city + ". " + question;
            fillPrompt(city == null ? question : placeDraft);
        };
        if (binding.etChatInput.length() == 0) apply.run();
        else new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                .setTitle("Thay câu hỏi đang viết?").setMessage(question)
                .setNegativeButton("Giữ lại",null).setPositiveButton("Thay thế",(dialog,which) -> apply.run()).show();
    }

    private void fillPrompt(String text) {
        binding.etChatInput.setText(text);
        binding.etChatInput.requestFocus();
        binding.etChatInput.setSelection(text.length());
    }

    private void sendMessage() {
        String text = binding.etChatInput.getText() == null ? "" : binding.etChatInput.getText().toString().trim();
        if (text.isEmpty() || !binding.btnSendChat.isEnabled()) return;
        if (text.length() > 4000) {
            binding.etChatInput.setError("Câu hỏi tối đa 4.000 ký tự.");
            return;
        }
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

    private void resetContext() {
        if (matchingTours != null) matchingTours.cancel();
        if (inFlight != null) inFlight.cancel();
        matchingTours = null;
        inFlight = null;
        sessionId = java.util.UUID.randomUUID().toString();
        activePlan = null;
        currentTours = null;
        threadPlace = null;
        history.clear();
    }

    private void send(String text, boolean retry) {
        if(!retry){EnvironmentTheme theme=EnvironmentTheme.detect(text);if(theme==null&&!EnvironmentTheme.explicitAmbiguous(text)&&generated.equals(text))theme=EnvironmentVisuals.destinationContext(destination());EnvironmentVisuals.activateContext(host,theme);}
        if (generated.equals(text)) {
            if (!history.isEmpty() && !ExploreFilters.normalize(destination()).equals(ExploreFilters.normalize(threadPlace))) {
                resetContext();
            }
            threadPlace = destination();
        }
        List<Map<String, String>> previous = new ArrayList<>(history.subList(Math.max(0,history.size()-6),history.size()));
        previous.removeIf(turn -> turn.get("content") == null || turn.get("content").length() > 8000);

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

        ItineraryModels.AiChatRequest request = new ItineraryModels.AiChatRequest(text, previous);
        request.sessionId = sessionId;request.agentMode=true;
        request.plannerState = activePlan;
        request.currentTours = currentTours;
        if (generated.equals(text)) {
            request.destination = destination();
            if (!estimating) {
                String[] interests = {"Địa điểm đi bộ", "Quán ăn đặc sản", "Điểm tham quan thiên nhiên", "Khu nghỉ dưỡng", "Di tích lịch sử"};
                request.localPlaceQuery = interests[preference] + " tại " + request.destination;
            }
        }
        String normalized = ExploreFilters.normalize(text);
        boolean planning = activePlan != null || currentTours != null || generated.equals(text)
                || normalized.matches(".*(lich trinh|chuyen di|tour|[0-9]+ ngay|luu tru|khach san|gia ve|chi phi).*");
        if (placeDraft != null && text.equals(placeDraft)) {
            // A venue question should not inherit the package tour search or another city's history.
            request.destination = placeDestination;
            request.currentTours = null;
            request.plannerState = null;
            request.history = new ArrayList<>();
            request.sessionId = java.util.UUID.randomUUID().toString();
            planning = false;
        }
        StopDraft stopDraft = generated.equals(text) && !estimating
                ? new StopDraft(destination(),plannedStop,days).withPlace(chosenPlace) : null;
        requestAnswer(text,request,planning,stopDraft);
    }

    private void matchCatalog(ChatTurn turn) {
        if (matchingTours != null) matchingTours.cancel();
        matchingTours = ApiClient.get(host).getTours();
        matchingTours.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<List<CatalogItem>> call, @NonNull Response<List<CatalogItem>> result) {
                if (disposed || call != matchingTours || !result.isSuccessful() || result.body() == null) return;
                List<ItineraryModels.Trip> matches = TourMatches.matching(turn.text,result.body());
                int position = messages.indexOf(turn);
                if (position < 0 || matches.isEmpty()) return;
                turn.answer.tours = matches;
                if (position == messages.size()-1) currentTours = matches;
                adapter.notifyItemChanged(position);
            }
            @Override public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable error) {
                // The original answer remains readable when the catalog is unavailable.
            }
        });
    }

    private void requestAnswer(String text, ItineraryModels.AiChatRequest request, boolean structured, StopDraft stopDraft) {
        final String requestAccount=AppActionRouter.account(host);
        boolean support=structured||Boolean.TRUE.equals(request.agentMode);
        inFlight = support ? ApiClient.get(host).planChat(request) : ApiClient.get(host).chatAi(request);
        inFlight.enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<ItineraryModels.AiChatResponse> call,
                                           @NonNull Response<ItineraryModels.AiChatResponse> response) {
                        if (disposed || call != inFlight || host.isDestroyed() || host.isFinishing()) return;
                        if (support && (response.code() == 404 || response.code() == 405)) {
                            request.agentMode=false;
                            requestAnswer(text, request, false, stopDraft);
                            return;
                        }
                        binding.aiStatus.setVisibility(android.view.View.GONE);
                        binding.btnSendChat.setEnabled(true);
                        if (!response.isSuccessful() || response.body() == null) {
                            onFailure(call, new java.io.IOException("Chat unavailable"));
                            return;
                        }
                        var answer = response.body();
                        boolean sameAgentAccount=requestAccount.equals(AppActionRouter.account(host));if(!sameAgentAccount)answer.appActions=null;
                        if (android.text.TextUtils.isEmpty(answer.reply) && android.text.TextUtils.isEmpty(answer.answer)
                                && (!answer.success || android.text.TextUtils.isEmpty(answer.message))) {
                            onFailure(call, new java.io.IOException("Empty reply"));
                            return;
                        }
                        String reply = answer.getBestReply();
                        ChatTurn turn = new ChatTurn("assistant", reply);
                        turn.answer = answer;
                        turn.stopDraft = stopDraft;
                        turn.placeQuery = request.localPlaceQuery;
                        turn.placeDestination = request.destination;
                        if (answer.itinerary != null && answer.itinerary.usable()) activePlan = answer.itinerary;
                        if (answer.tours != null && !answer.tours.isEmpty()) currentTours = answer.tours;
                        messages.add(turn);
                        if (structured && !"lookup_booking".equals(answer.action) && !"resend_ticket".equals(answer.action) && (answer.tours == null || answer.tours.isEmpty()) &&
                                (answer.itinerary == null || !answer.itinerary.usable()) && (answer.appActions==null||answer.appActions.isEmpty())) matchCatalog(turn);
                        Map<String, String> botHist = new HashMap<>();
                        botHist.put("role", "assistant");
                        botHist.put("content", reply);
                        history.add(botHist);
                        adapter.notifyItemInserted(messages.size() - 1);
                        LinearLayoutManager manager = (LinearLayoutManager) binding.rvChat.getLayoutManager();
                        if (manager != null) manager.scrollToPositionWithOffset(messages.size()-1,0);
                        if(sameAgentAccount&&binding.getRoot().isShown()&&AppActionRouter.executeDirect(host,answer,text,null,0))adapter.notifyItemChanged(messages.size()-1);
                    }

                    @Override
                    public void onFailure(@NonNull Call<ItineraryModels.AiChatResponse> call, @NonNull Throwable t) {
                        if (disposed || call != inFlight || host.isDestroyed() || host.isFinishing()) return;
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
