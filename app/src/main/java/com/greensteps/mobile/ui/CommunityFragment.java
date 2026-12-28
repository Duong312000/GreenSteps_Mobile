package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.BookingModels;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.FragmentCommunityBinding;
import com.greensteps.mobile.databinding.ItemCommunityPostBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CommunityFragment extends Fragment {
    private final java.util.Set<String> expandedPosts = new java.util.HashSet<>();

    private FragmentCommunityBinding binding;
    private final List<CustomerModels.CommunityPost> items = new ArrayList<>();
    private FullApiModels.ChallengeResponse challenge;
    private RecyclerView.Adapter<VH> adapter;
    private int tabMode = 0;
    private int feedScrollDelta;
    private boolean headerCompact;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentCommunityBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        View.OnClickListener compose = v -> {
            if (!new com.greensteps.mobile.data.local.SessionManager(requireContext()).isLoggedIn()) {
                startActivity(new Intent(requireContext(), AuthActivity.class));
                return;
            }
            joinLauncher.launch(new Intent(requireContext(), CommunityActivity.class).putExtra("compose", true));
        };
        binding.btnCommNewPost.setOnClickListener(compose);
        binding.compactCommNewPost.setOnClickListener(compose);
        headerCompact = false;
        feedScrollDelta = 0;

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemCommunityPostBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position, @NonNull java.util.List<Object> changes) {
                if (changes.isEmpty() || tabMode == 2 || (!changes.contains("reaction") && !changes.contains("confirmed"))) {
                    onBindViewHolder(holder, position);
                    return;
                }
                bindReaction(holder, items.get(position));
                if (changes.contains("confirmed")) Motion.acknowledge(holder.b.labelLike);
            }

            private void bindReaction(VH holder, CustomerModels.CommunityPost post) {
                holder.b.tvPostStats.setText(holder.itemView.getResources().getString(R.string.post_engagement, post.getLikesCount(), post.getCommentsCount()));
                boolean active = liked.contains(post.id);
                holder.b.labelLike.setText(active ? R.string.feed_liked : R.string.feed_like);
                int color = androidx.core.content.ContextCompat.getColor(holder.itemView.getContext(),
                        active ? R.color.gs_primary : R.color.gs_text_secondary);
                holder.b.labelLike.setTextColor(color);
                holder.b.labelLike.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(color));
                holder.b.actionLike.setEnabled(!pendingLikes.contains(post.id));
                holder.b.actionLike.setAlpha(pendingLikes.contains(post.id) ? .55f : 1f);
                holder.b.actionLike.setSelected(active);
                holder.b.actionLike.setBackgroundColor(androidx.core.content.ContextCompat.getColor(
                        holder.itemView.getContext(), active ? R.color.gs_mint_surface : R.color.gs_bg_primary));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                holder.b.tvPostDestPill.setVisibility(View.VISIBLE);
                holder.b.tvPostDestPill.setOnClickListener(null);
                holder.b.tvPostDestPill.setClickable(false);
                holder.b.tvPostDestPill.setContentDescription(null);
                holder.b.expandPost.setVisibility(View.GONE);
                holder.b.openTrip.setVisibility(View.GONE);
                holder.b.tvPostContent.setMaxLines(5);
                holder.b.album.setVisibility(View.GONE);
                holder.b.extraPhotos.removeAllViews();
                holder.b.ivPostPhoto.setOnClickListener(null);
                holder.b.ivPostPhoto.setClickable(false);
                holder.b.feedActions.setVisibility(View.GONE);
                if (tabMode == 2) {
                    FullApiModels.ChallengeResponse current = challenge;
                    holder.b.tvPostAuthor.setText(FormatUtils.safeText(current.title, "Thử thách tuần này"));
                    Glide.with(holder.itemView).clear(holder.b.ivPostAvatar);
                    holder.b.ivPostAvatar.setImageResource(R.drawable.greensteps_logo_header);
                    holder.b.tvPostMeta.setText(current.participantCount == null
                            ? "Cộng đồng GreenSteps" : current.participantCount + " người tham gia");
                    holder.b.tvPostDestPill.setText(current.joined ? "Đã tham gia" : "Tuần này");
                    holder.b.tvPostContent.setText(current.description);
                    holder.b.tvPostHashtags.setVisibility(current.tag().isEmpty() ? View.GONE : View.VISIBLE);
                    holder.b.tvPostHashtags.setText("#" + current.tag());
                    String image = com.greensteps.mobile.config.AppConfig.resolveImageUrl(current.image);
                    holder.b.ivPostPhoto.setVisibility(image.isEmpty() ? View.GONE : View.VISIBLE);
                    Glide.with(holder.itemView).load(image).centerCrop().error(R.drawable.bg_image_placeholder).transition(Motion.photoFade()).into(holder.b.ivPostPhoto);
                    holder.b.tvPostStats.setVisibility(View.VISIBLE);
                    holder.b.tvPostStats.setText(current.reward());
                    holder.b.btnPostDetail.setVisibility(current.canJoin() ? View.VISIBLE : View.GONE);
                    holder.b.btnPostDetail.setText("Tham gia");
                    holder.b.btnPostDetail.setOnClickListener(v -> enterChallenge(current));
                    holder.b.standings.setText(current.standings());
                    holder.b.standings.setVisibility(current.standings().isEmpty() ? View.GONE : View.VISIBLE);
                    holder.itemView.setOnClickListener(null);
                    return;
                }
                holder.b.standings.setVisibility(View.GONE);
                holder.b.btnPostDetail.setText("Xem bài →");
                CustomerModels.CommunityPost post = items.get(position);
                if (post.itemId != null) {
                    holder.b.ivPostPhoto.setVisibility(View.GONE);
                    holder.b.tvPostHashtags.setVisibility(View.GONE);
                    holder.b.btnPostDetail.setVisibility(View.GONE);
                    holder.b.tvPostStats.setText("");
                    holder.b.tvPostDestPill.setText("Đã lưu");
                    holder.b.tvPostMeta.setText("");
                    Glide.with(holder.itemView).clear(holder.b.ivPostAvatar);
                    holder.b.ivPostAvatar.setImageResource(R.drawable.greensteps_logo_header);
                    holder.b.tvPostAuthor.setText("Bài viết đã lưu");
                    holder.b.tvPostContent.setText(post.text == null ? "Đang tải bài viết…" : post.text);
                    holder.itemView.setOnClickListener(v -> {
                        post.text = null;
                        int index = items.indexOf(post);
                        if (index >= 0 && tabMode == 1) adapter.notifyItemChanged(index);
                    });
                    if (post.text == null && !post.fetching) {
                        post.fetching = true;
                        SavedPostLoader.resolve(holder.itemView.getContext(), post, allPosts,
                                index -> {
                                    if (binding == null || tabMode != 1) return;
                                    int visible = items.indexOf(post);
                                    if (visible >= 0) {
                                        items.set(visible, allPosts.get(index));
                                        adapter.notifyItemChanged(visible);
                                    }
                                });
                    }
                    return;
                }
                holder.b.tvPostAuthor.setText(post.getAuthorName());
                String timeText = FormatUtils.safeText(post.time, FormatUtils.safeText(post.createdAt, "Gần đây"));
                String locText = FormatUtils.safeText(post.dest, FormatUtils.safeText(post.location, "")).trim();
                holder.b.tvPostMeta.setText(displayTime(timeText));
                if (locText.isEmpty()) holder.b.tvPostDestPill.setVisibility(View.GONE);
                else {
                    holder.b.tvPostDestPill.setText(locText + "  ↗");
                    holder.b.tvPostDestPill.setContentDescription("Khám phá " + locText);
                    holder.b.tvPostDestPill.setOnClickListener(v -> openPlace(locText,post.getDisplayImage()));
                }
                String body = post.getDisplayText();
                java.util.regex.Matcher trip = java.util.regex.Pattern.compile("https?://[^/ ]+/schedule/([a-zA-Z0-9_-]+)[^\\s]*").matcher(body);
                if (trip.find()) {
                    String tripId = trip.group(1);
                    holder.b.openTrip.setVisibility(View.VISIBLE);
                    holder.b.openTrip.setOnClickListener(v -> startActivity(new Intent(requireContext(), ScheduleEditorActivity.class)
                            .putExtra("id", tripId).putExtra("title", post.tripName)));
                    body = body.substring(0, trip.start()).replaceFirst("(?i)xem và tham gia(?: tại)?:\\s*$", "").trim()
                            + body.substring(trip.end());
                }
                boolean expanded = post.id != null && expandedPosts.contains(post.id);
                holder.b.tvPostContent.setMaxLines(expanded ? Integer.MAX_VALUE : 5);
                holder.b.expandPost.setText(expanded ? "Thu gọn" : getString(R.string.expand_post));
                holder.b.tvPostContent.setText(body);
                holder.b.tvPostContent.post(() -> {
                    int index = holder.getBindingAdapterPosition();
                    if (binding == null || tabMode == 2 || index < 0 || index >= items.size() || items.get(index) != post) return;
                    android.text.Layout lines = holder.b.tvPostContent.getLayout();
                    boolean cut = lines != null && lines.getLineCount() > 0 && lines.getEllipsisCount(lines.getLineCount()-1) > 0;
                    holder.b.expandPost.setVisibility(expanded || cut ? View.VISIBLE : View.GONE);
                });
                holder.b.expandPost.setOnClickListener(v -> {
                    boolean open = holder.b.tvPostContent.getMaxLines() == 5;
                    if (post.id != null) {
                        if (open) expandedPosts.add(post.id);
                        else expandedPosts.remove(post.id);
                    }
                    holder.b.tvPostContent.setMaxLines(open ? Integer.MAX_VALUE : 5);
                    holder.b.expandPost.setText(open ? "Thu gọn" : getString(R.string.expand_post));
                    if (!open) {
                        int at = holder.getBindingAdapterPosition();
                        if (at >= 0 && binding.rvCommFeed.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager)
                            ((androidx.recyclerview.widget.LinearLayoutManager) binding.rvCommFeed.getLayoutManager()).scrollToPositionWithOffset(at,0);
                    }
                });

                String tags = post.getHashtagsText();
                if (tags.isEmpty()) {
                    holder.b.tvPostHashtags.setVisibility(View.GONE);
                } else {
                    holder.b.tvPostHashtags.setVisibility(View.VISIBLE);
                    holder.b.tvPostHashtags.setText(tags);
                    holder.b.tvPostHashtags.setOnClickListener(v -> {
                        var options = PostTopics.of(post).values().toArray(new String[0]);
                        if (options.length == 1) applyTopic(options[0], true);
                        else new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Lọc theo chủ đề").setItems(options, (d,i) -> {
                                    if (binding != null && tabMode != 2) applyTopic(options[i], true);
                                }).show();
                    });
                }

                String avatarUrl = post.getAvatarUrl();
                Glide.with(CommunityFragment.this)
                        .load(avatarUrl.isEmpty() ? null : avatarUrl)
                        .placeholder(R.drawable.ic_nav_profile)
                        .error(R.drawable.ic_nav_profile)
                        .circleCrop()
                        .into(holder.b.ivPostAvatar);

                List<String> photos = post.photoUrls();
                String photoUrl = photos.isEmpty() ? "" : photos.get(0);
                if (photoUrl.isEmpty()) {
                    holder.b.ivPostPhoto.setVisibility(View.GONE);
                } else {
                    holder.b.ivPostPhoto.setVisibility(View.VISIBLE);
                    Glide.with(CommunityFragment.this)
                            .load(photoUrl)
                            .placeholder(R.color.gs_surface_subtle)
                            .error(R.color.gs_surface_subtle)
                            .fitCenter()
                            .transition(Motion.photoFade()).into(holder.b.ivPostPhoto);
                    PhotoViewer.attach(holder.b.ivPostPhoto, photos, 0);
                    if (photos.size() > 1) {
                        float scale = getResources().getDisplayMetrics().density;
                        for (int index = 1; index < photos.size(); index++) {
                            String url = photos.get(index);
                            android.widget.ImageView tile = new android.widget.ImageView(holder.itemView.getContext());
                            int size = Math.round(104 * scale);
                            android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(size,size);
                            params.setMarginEnd(Math.round(5 * scale));
                            holder.b.extraPhotos.addView(tile, params);
                            tile.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                            Glide.with(holder.itemView).load(url).centerCrop().error(R.drawable.bg_image_placeholder).into(tile);
                            PhotoViewer.attach(tile,photos,index);
                        }
                        holder.b.album.setVisibility(View.VISIBLE);
                        holder.b.album.scrollTo(0,0);
                    }
                }

                holder.b.tvPostStats.setVisibility(View.VISIBLE);
                holder.b.btnPostDetail.setVisibility(View.GONE);
                holder.b.feedActions.setVisibility(View.VISIBLE);
                bindReaction(holder, post);
                holder.b.actionLike.setOnClickListener(v -> toggleLike(post));
                holder.b.actionComment.setOnClickListener(v -> quickComments(post));
                holder.b.actionShare.setOnClickListener(v -> {
                    Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, post.getAuthorName() + "\n" + post.getDisplayText() + "\nhttps://greensteps-livid.vercel.app/community#" + android.net.Uri.encode(post.id == null ? "" : post.id));
                    startActivity(Intent.createChooser(send, "Chia sẻ bài viết"));
                });
                holder.itemView.setOnClickListener(v -> openDetail(post));
            }

            @Override
            public int getItemCount() {
                return tabMode == 2 ? (challenge == null ? 0 : 1) : items.size();
            }
        };

        binding.rvCommFeed.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvCommFeed.setAdapter(adapter);
        binding.swipeComm.setOnRefreshListener(() -> {
            setHeaderCompact(false);
            reloadActiveTab();
        });
        binding.rvCommFeed.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (binding == null || binding.rvCommFeed != rv) return;
                if (!rv.canScrollVertically(-1)) {
                    if (headerCompact) rv.post(() -> {
                        if (binding != null && binding.rvCommFeed == rv && !rv.canScrollVertically(-1)) setHeaderCompact(false);
                    });
                    feedScrollDelta = 0;
                    return;
                }
                if (dy == 0 || tabMode == 2) return;
                android.view.accessibility.AccessibilityManager access = (android.view.accessibility.AccessibilityManager)
                        rv.getContext().getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
                if (access != null && access.isTouchExplorationEnabled()) return;
                if ((feedScrollDelta > 0 && dy < 0) || (feedScrollDelta < 0 && dy > 0)) feedScrollDelta = 0;
                feedScrollDelta += dy;
                int threshold = (int) (rv.getResources().getDisplayMetrics().density * (headerCompact ? 24 : 40));
                if ((!headerCompact && feedScrollDelta >= threshold) || (headerCompact && feedScrollDelta <= -threshold)) {
                    boolean compact = feedScrollDelta > 0;
                    feedScrollDelta = 0;
                    rv.post(() -> {
                        if (binding != null && binding.rvCommFeed == rv && (!compact || rv.canScrollVertically(-1))) {
                            setHeaderCompact(compact);
                        }
                    });
                }
            }
        });

        binding.cgCommTab.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            setHeaderCompact(false);
            binding.rvCommFeed.stopScroll();
            binding.rvCommFeed.scrollToPosition(0);
            int id = ids.get(0);
            if (id == R.id.chipCommAll) {
                tabMode = 0;
            } else if (id == R.id.chipCommSaved) {
                tabMode = 1;
            } else {
                tabMode = 2;
            }
            allPosts.clear();
            topic = null;
            binding.activeTopic.setVisibility(View.GONE);
            items.clear();
            challenge = null;
            adapter.notifyDataSetChanged();
            binding.tvCommEmpty.setVisibility(View.GONE);
            reloadActiveTab();
        });

        binding.activeTopic.setOnClickListener(v -> applyTopic(null, true));
        binding.topics.setOnClickListener(v -> loadTrendingHashtags());
        loadPosts(false);
    }

    private void setHeaderCompact(boolean compact) {
        if (binding == null || headerCompact == compact) return;
        headerCompact = compact;
        feedScrollDelta = 0;
        binding.btnCommNewPost.setVisibility(compact ? View.GONE : View.VISIBLE);
        binding.compactCommNewPost.setVisibility(compact ? View.VISIBLE : View.GONE);
        binding.communityHeaderTrail.setVisibility(compact ? View.GONE : View.VISIBLE);
    }

    private void reloadActiveTab() {
        binding.topics.setVisibility(tabMode == 2 ? View.GONE : View.VISIBLE);
        if (tabMode == 0) loadPosts(false);
        else if (tabMode == 1) loadPosts(true);
        else loadChallenge();
    }

    static String displayTime(String value) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                long millis = java.time.Instant.parse(value).toEpochMilli();
                long minutes = (System.currentTimeMillis() - millis) / 60000;
                if (minutes >= 0 && minutes < 1) return "Vừa xong";
                if (minutes > 0 && minutes < 60) return minutes + " phút trước";
                if (minutes >= 60 && minutes < 1440) return (minutes / 60) + " giờ trước";
                return new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
                        .format(new java.util.Date(millis));
            } catch (java.time.format.DateTimeParseException ignored) {
                // The API also returns ready-to-display labels.
            }
        }
        return value.replaceFirst("^(....)-(..)-(..)T.*", "$3/$2/$1");
    }

    private final java.util.Set<String> liked = new java.util.HashSet<>();
    private final java.util.Set<String> pendingLikes = new java.util.HashSet<>();
    private final androidx.activity.result.ActivityResultLauncher<Intent> detailLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                applyDetailChanges(data);
            });

    private void applyDetailChanges(Intent data) {
        if (data == null) return;
        String id = data.getStringExtra("postId");
        if (id == null || tabMode == 2) return;
        if (data.getBooleanExtra("postEdited",false) || data.getBooleanExtra("postDeleted",false)) { reloadActiveTab(); return; }
        Boolean saved = data.getBooleanExtra("saveConfirmed", false) ? data.getBooleanExtra("saved", false) : null;
        int index = FeedChange.apply(allPosts,items,id,data.getIntExtra("commentsAdded",0),saved,tabMode == 1);
        if (index >= 0 && binding != null && tabMode == 1 && Boolean.FALSE.equals(saved)) {
            adapter.notifyItemRemoved(index);
            if (topic != null) binding.activeTopic.setText(topic + "  ·  " + items.size() + " bài     ×  Bỏ lọc");
            if (items.isEmpty()) {
                binding.tvCommEmpty.setText(topic == null ? "Bạn chưa lưu bài viết nào." : "Chưa có bài thuộc chủ đề này.");
                binding.tvCommEmpty.setVisibility(View.VISIBLE);
            }
        }
        updateLike(id, data.getBooleanExtra("liked", false));
    }

    private void updateLike(String id, boolean active) {
        boolean changed = active ? liked.add(id) : liked.remove(id);
        if (binding == null || tabMode == 2) return;
        for (int i = 0; i < items.size(); i++) {
            CustomerModels.CommunityPost item = items.get(i);
            if (!java.util.Objects.equals(item.id, id)) continue;
            if (changed) item.likes = Math.max(0, item.getLikesCount() + (active ? 1 : -1));
            adapter.notifyItemChanged(i, changed ? "confirmed" : "reaction");
        }
    }

    private void toggleLike(CustomerModels.CommunityPost post) {
        if (!new com.greensteps.mobile.data.local.SessionManager(requireContext()).isLoggedIn()) {
            startActivity(new Intent(requireContext(), AuthActivity.class));
            return;
        }
        String id = post.id;
        if (id == null || !pendingLikes.add(id)) return;
        boolean active = liked.contains(id);
        updateLike(id, active);
        Call<BookingModels.BasicResponse> request = active
                ? ApiClient.get(requireContext()).unlikeCommunityPost(id)
                : ApiClient.get(requireContext()).likeCommunityPost(id);
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                             @NonNull Response<BookingModels.BasicResponse> response) {
                finishLike(response.isSuccessful());
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable error) {
                finishLike(false);
            }
            private void finishLike(boolean ok) {
                pendingLikes.remove(id);
                updateLike(id, ok != active);
                if (binding == null) return;
                if (!ok) android.widget.Toast.makeText(requireContext(), "Chưa cập nhật được lượt thích.", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    private final Map<String,String> drafts = new java.util.HashMap<>();
    private com.google.android.material.bottomsheet.BottomSheetDialog commentsSheet;

    private Runnable updateComposer;

    @Override public void onResume() {
        super.onResume();
        if (updateComposer != null) updateComposer.run();
    }

    private com.google.android.material.bottomsheet.BottomSheetDialog placeSheet;
    private final androidx.activity.result.ActivityResultLauncher<Intent> placePicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (data == null || result.getResultCode() != android.app.Activity.RESULT_OK || !(getActivity() instanceof MainActivity)) return;
                String place = data.getStringExtra("destination");
                if (place == null || place.trim().isEmpty()) return;
                String city = data.getStringExtra("foodCity");
                MainActivity main = (MainActivity) getActivity();
                String fromPost = data.getStringExtra("postCity");
                if (fromPost != null && !ExploreFilters.normalize(fromPost).equals(ExploreFilters.normalize(place)))
                    main.showStopPlanner(fromPost,place,data.getStringExtra("chosenPlace"));
                else if (city == null) main.showPlanner(place);
                else main.showFoodPlanner(city,place,data.getStringExtra("chosenPlace"));
            });

    private void openPlace(String place, String image) {
        var sheet = new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        placeSheet = sheet;
        var ui = com.greensteps.mobile.databinding.SheetPostPlaceBinding.inflate(getLayoutInflater());
        sheet.setContentView(ui.getRoot());
        ui.placeName.setText(place);
        int asset = switch (ExploreFilters.normalize(place)) {
            case "da lat" -> R.drawable.gs_dalat;
            case "hoi an" -> R.drawable.gs_hoian;
            case "da nang" -> R.drawable.gs_danang;
            case "phu yen" -> R.drawable.gs_coast;
            default -> 0;
        };
        if (asset != 0) ui.scenery.setImageResource(asset);
        else Glide.with(this).load(image).placeholder(R.drawable.gs_horizon).error(R.drawable.gs_horizon).into(ui.scenery);
        ui.plan.setOnClickListener(v -> {
            sheet.dismiss();
            ((MainActivity)requireActivity()).showPlanner(place);
        });
        ui.map.setOnClickListener(v -> {
            sheet.dismiss();
            placePicker.launch(new Intent(requireContext(),InteractiveMapActivity.class).putExtra("placeSearch",place).putExtra("postCity",place));
        });
        ui.food.setOnClickListener(v -> {
            sheet.dismiss();
            placePicker.launch(new Intent(requireContext(),LocalFoodActivity.class).putExtra("destination",place));
        });
        sheet.setOnDismissListener(d -> { if (placeSheet == sheet) placeSheet = null; });
        sheet.show();
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
    }

    private void quickComments(CustomerModels.CommunityPost post) {
        if (post.id == null) return;
        var sheet = new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        commentsSheet = sheet;
        var ui = com.greensteps.mobile.databinding.BottomSheetCommentsBinding.inflate(getLayoutInflater());
        sheet.setContentView(ui.getRoot());
        updateComposer = () -> {
            boolean member = new com.greensteps.mobile.data.local.SessionManager(requireContext()).isLoggedIn();
            ui.composer.setVisibility(member ? View.VISIBLE : View.GONE);
            ui.signIn.setVisibility(member ? View.GONE : View.VISIBLE);
        };
        updateComposer.run();
        ui.signIn.setOnClickListener(v -> startActivity(new Intent(requireContext(), AuthActivity.class)));
        ui.input.setText(drafts.get(post.id));
        sheet.setOnDismissListener(d -> {
            if (ui.input.length() > 0) drafts.put(post.id,ui.input.getText().toString());
            else drafts.remove(post.id);
            if (commentsSheet == sheet) {
                commentsSheet = null;
                updateComposer = null;
                commentVersion++;
            }
        });
        ui.detail.setOnClickListener(v -> { sheet.dismiss(); openDetail(post); });
        ui.send.setOnClickListener(v -> {
            String text = ui.input.getText().toString().trim();
            if (text.isEmpty() || text.length() > 2000) {
                ui.input.setError("Nhập từ 1 đến 2.000 ký tự.");
                return;
            }
            if (!new com.greensteps.mobile.data.local.SessionManager(requireContext()).isLoggedIn()) {
                startActivity(new Intent(requireContext(), AuthActivity.class));
                return;
            }
            ui.send.setEnabled(false);
            ApiClient.get(requireContext()).addPostComment(post.id,new FullApiModels.AddCommentRequest(text))
                    .enqueue(new Callback<>() {
                        @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> c,
                                                         @NonNull Response<BookingModels.BasicResponse> r) {
                            if (binding == null) return;
                            ui.send.setEnabled(true);
                            if (!r.isSuccessful()) { ui.input.setError("Chưa gửi được bình luận."); return; }
                            if (text.equals(ui.input.getText().toString().trim())) ui.input.setText("");
                            if (text.equals(drafts.get(post.id))) drafts.remove(post.id);
                            post.comments = post.getCommentsCount()+1;
                            int index = items.indexOf(post);
                            if (index >= 0 && tabMode != 2) adapter.notifyItemChanged(index);
                            if (commentsSheet == sheet) readComments(post.id,ui);
                        }
                        @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> c, @NonNull Throwable t) {
                            ui.send.setEnabled(true);
                            ui.input.setError("Mất kết nối. Kiểm tra bình luận trước khi gửi lại.");
                        }
                    });
        });
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
        readComments(post.id,ui);
    }

    private int commentVersion;
    private void readComments(String id, com.greensteps.mobile.databinding.BottomSheetCommentsBinding ui) {
        int version = ++commentVersion;
        ui.comments.setText(R.string.ui_tv_comments_block);
        ui.comments.setOnClickListener(null);
        ApiClient.get(requireContext()).getPostComments(id).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<List<FullApiModels.CommentItem>> c,
                                             @NonNull Response<List<FullApiModels.CommentItem>> r) {
                if (version != commentVersion || binding == null) return;
                if (!r.isSuccessful() || r.body() == null) { retry(); return; }
                android.text.SpannableStringBuilder body = new android.text.SpannableStringBuilder();
                for (var item : r.body()) {
                    if (item == null) continue;
                    int start = body.length();
                    body.append(item.displayAuthor());
                    body.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start,body.length(),33);
                    body.append("\n").append(FormatUtils.safeText(item.content,""));
                    if (item.replies != null && !item.replies.isEmpty())
                        body.append("\n").append(String.valueOf(item.replies.size())).append(" phản hồi trong chi tiết");
                    body.append("\n\n");
                }
                boolean empty = body.length() == 0;
                var params = ui.threadScroll.getLayoutParams();
                params.height = Math.round((empty ? 128 : 260) * getResources().getDisplayMetrics().density);
                ui.threadScroll.setLayoutParams(params);
                ui.comments.setGravity(empty ? android.view.Gravity.CENTER : android.view.Gravity.START);
                if (empty) {
                    var icon = androidx.core.content.ContextCompat.getDrawable(requireContext(), R.drawable.ic_feed_comment);
                    if (icon != null) {
                        int size = Math.round(30 * getResources().getDisplayMetrics().density);
                        icon.mutate().setTint(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.gs_primary));
                        icon.setBounds(0, 0, size, size);
                        ui.comments.setCompoundDrawables(null, icon, null, null);
                        ui.comments.setCompoundDrawablePadding(size / 3);
                    }
                } else ui.comments.setCompoundDrawables(null, null, null, null);
                ui.comments.setText(empty ? "Chưa có bình luận nào" : body);
            }
            @Override public void onFailure(@NonNull Call<List<FullApiModels.CommentItem>> c, @NonNull Throwable t) { retry(); }
            private void retry() {
                if (version != commentVersion || binding == null) return;
                ui.comments.setText("Chạm để tải lại bình luận.");
                ui.comments.setOnClickListener(v -> readComments(id,ui));
            }
        });
    }

    private void openDetail(CustomerModels.CommunityPost post) {
        if (pendingLikes.contains(post.id)) return;
        Intent i = new Intent(requireContext(), CommunityPostDetailActivity.class);
        i.putExtra("postId", post.id);
        i.putExtra("postType",post.postType);
        i.putStringArrayListExtra("photos", post.photoUrls());
        i.putExtra("saved", post.isSaved || tabMode == 1);
        i.putExtra("avatar", post.getAvatarUrl());
        i.putExtra("tags", post.getHashtagsText());
        i.putExtra("title", FormatUtils.safeText(post.tripName, FormatUtils.safeText(post.title, post.getAuthorName())));
        i.putExtra("author", post.getAuthorName());
        i.putExtra("content", post.getDisplayText());
        i.putExtra("liked", liked.contains(post.id));
        i.putExtra("draft", drafts.remove(post.id));
        detailLauncher.launch(i);
    }

    private final List<CustomerModels.CommunityPost> allPosts = new ArrayList<>();
    private String topic;

    private void applyTopic(String selected, boolean scroll) {
        boolean reveal = topic == null && selected != null;
        topic = selected;
        items.clear();
        for (var post : allPosts)
            if (selected == null || PostTopics.of(post).containsKey(PostTopics.key(selected))) items.add(post);
        binding.activeTopic.setVisibility(selected == null ? View.GONE : View.VISIBLE);
        if (reveal) Motion.rise(binding.activeTopic);
        if (selected != null) {
            binding.activeTopic.setText(selected + "  ·  " + items.size() + " bài     ×  Bỏ lọc");
            binding.tvCommEmpty.setText("Chưa có bài thuộc chủ đề này.");
        }
        binding.tvCommEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
        if (scroll) {
            setHeaderCompact(false);
            binding.rvCommFeed.stopScroll();
            binding.rvCommFeed.scrollToPosition(0);
        }
    }

    private void chooseTopic(List<Map<String,Object>> trending) {
        var names = new java.util.LinkedHashMap<String,String>();
        var counts = new java.util.HashMap<String,Integer>();
        for (var post : allPosts) {
            var tags = PostTopics.of(post);
            names.putAll(tags);
            for (String key : tags.keySet()) counts.merge(key, 1, Integer::sum);
        }
        var keys = new java.util.LinkedHashSet<String>();
        if (trending != null) for (var row : trending) {
            if (row == null || row.get("tag") == null) continue;
            String key = PostTopics.key(row.get("tag").toString());
            if (names.containsKey(key)) keys.add(key);
        }
        keys.addAll(names.keySet());
        if (keys.isEmpty()) {
            android.widget.Toast.makeText(requireContext(),"Chưa có chủ đề trong danh sách này.",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        var tags = new ArrayList<>(keys);
        if (tags.size() == 1) {
            applyTopic(names.get(tags.get(0)), true);
            return;
        }
        String[] labels = new String[tags.size()];
        for (int i = 0; i < tags.size(); i++)
            labels[i] = names.get(tags.get(i)) + "   ·   " + counts.get(tags.get(i)) + " bài";
        int version = feedVersion;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Chủ đề trong bảng tin")
                .setItems(labels, (d,i) -> {
                    if (binding != null && version == feedVersion) applyTopic(names.get(tags.get(i)), true);
                }).show();
    }

    private void loadTrendingHashtags() {
        int version = feedVersion;
        ApiClient.get(requireContext()).getTrendingHashtags().enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<List<Map<String,Object>>> c,
                    @NonNull Response<List<Map<String,Object>>> r) {
                if (binding != null && version == feedVersion && isResumed()) chooseTopic(r.body());
            }
            @Override public void onFailure(@NonNull Call<List<Map<String,Object>>> c, @NonNull Throwable t) {
                if (binding != null && version == feedVersion && isResumed()) chooseTopic(null);
            }
        });
    }

    private int feedVersion;

    private void showFeedFailure() {
        if (binding == null) return;
        String message = "Không tải được nội dung. Kéo xuống để thử lại.";
        if (adapter.getItemCount() == 0) {
            setHeaderCompact(false);
            binding.tvCommEmpty.setText(message);
            binding.tvCommEmpty.setVisibility(View.VISIBLE);
        } else {
            com.google.android.material.snackbar.Snackbar.make(binding.getRoot(), message,
                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG).show();
        }
    }

    private void loadPosts(boolean savedOnly) {
        int version = ++feedVersion;
        if (binding == null) return;
        binding.pbComm.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        binding.tvCommEmpty.setVisibility(View.GONE);
        Call<List<CustomerModels.CommunityPost>> call = savedOnly
                ? ApiClient.get(requireContext()).getSavedCommunityPosts()
                : ApiClient.get(requireContext()).getCommunityPosts();
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CustomerModels.CommunityPost>> call,
                                   @NonNull Response<List<CustomerModels.CommunityPost>> response) {
                if (binding == null || version != feedVersion) return;
                binding.swipeComm.setRefreshing(false);
                binding.pbComm.setVisibility(View.GONE);
                if (!response.isSuccessful() || response.body() == null) {
                    showFeedFailure();
                    return;
                }
                allPosts.clear();
                if (response.isSuccessful() && response.body() != null) {
                    for (CustomerModels.CommunityPost entry : response.body()) {
                        if (entry == null || (entry.itemId != null && entry.type != null && !"post".equals(entry.type))) continue;
                        allPosts.add(entry);
                    }
                }
                applyTopic(response.isSuccessful() ? topic : null, false);
                if (topic != null) return;
                binding.tvCommEmpty.setText(response.isSuccessful()
                        ? (savedOnly ? "Bạn chưa lưu bài viết nào." : "Chưa có bài viết nào.")
                        : "Không tải được bài viết. Kéo xuống để thử lại.");
                binding.tvCommEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<List<CustomerModels.CommunityPost>> call, @NonNull Throwable t) {
                if (binding == null || version != feedVersion) return;
                binding.swipeComm.setRefreshing(false);
                binding.pbComm.setVisibility(View.GONE);
                showFeedFailure();
            }
        });
    }

    private final androidx.activity.result.ActivityResultLauncher<Intent> joinLauncher = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == android.app.Activity.RESULT_OK && binding != null) reloadActiveTab();
            });

    private void enterChallenge(FullApiModels.ChallengeResponse current) {
        if (!new com.greensteps.mobile.data.local.SessionManager(requireContext()).isLoggedIn()) {
            startActivity(new Intent(requireContext(), AuthActivity.class));
            return;
        }
        joinLauncher.launch(new Intent(requireContext(), CommunityActivity.class)
                .putExtra("compose", true).putExtra("challengeId", current.id)
                .putExtra("hashtag", current.tag()));
    }

    public void showChallenge() {
        if (binding != null) binding.cgCommTab.check(R.id.chipCommChallenge);
    }

    private void loadChallenge() {
        int version = ++feedVersion;
        if (binding == null) return;
        binding.pbComm.setVisibility(View.VISIBLE);
        challenge = null;
        adapter.notifyDataSetChanged();
        ApiClient.get(requireContext()).getCurrentChallenge().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.ChallengeResponse> call,
                                   @NonNull Response<FullApiModels.ChallengeResponse> response) {
                if (binding == null || version != feedVersion) return;
                binding.swipeComm.setRefreshing(false);
                binding.pbComm.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    challenge = response.body();
                }
                adapter.notifyDataSetChanged();
                binding.tvCommEmpty.setText("Hiện chưa có thử thách.");
                binding.tvCommEmpty.setVisibility(challenge == null ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.ChallengeResponse> call, @NonNull Throwable t) {
                if (binding == null || version != feedVersion) return;
                binding.swipeComm.setRefreshing(false);
                binding.pbComm.setVisibility(View.GONE);
                showFeedFailure();
            }
        });
    }

    @Override
    public void onDestroyView() {
        feedVersion++;
        if (placeSheet != null) placeSheet.dismiss();
        if (commentsSheet != null) commentsSheet.dismiss();
        super.onDestroyView();
        binding = null;
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemCommunityPostBinding b;
        VH(ItemCommunityPostBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
