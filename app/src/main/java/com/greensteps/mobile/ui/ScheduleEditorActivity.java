package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.ItemTouchHelper;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityScheduleEditorBinding;
import com.greensteps.mobile.databinding.BottomSheetAddStopBinding;
import com.greensteps.mobile.databinding.ItemScheduleStopBinding;
import com.greensteps.mobile.util.EsriTileSource;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.MapMarkerHelper;
import com.greensteps.mobile.util.MapLocationAction;
import com.greensteps.mobile.util.GoogleMapsRenderer;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ScheduleEditorActivity extends AppCompatActivity {

    static class StopItem {
        int dayNumber = 1;
        String day = "Ngày 1";
        String time = "09:00";
        String title = "Điểm tham quan";
        String location = "Điểm đến xanh";
        final Map<String, Object> metadata = new HashMap<>();
        StopItem(){metadata.put("stopId",java.util.UUID.randomUUID().toString());}
        double cost = 0;
        Double carbon;
        Double lat;
        Double lng;
    }

    private ActivityScheduleEditorBinding binding;
    private String itineraryId;
    private String currentTitle = "Lịch trình du lịch";
    private String currentDestination = "Đà Lạt";
    private int totalDays = 1;
    private String currentStartDate, currentEndDate;
    private int activeDay = 1; // zero means all days
    // The map remains behind the itinerary at every sheet height.
    private boolean mapMode = true;
    private com.google.android.material.bottomsheet.BottomSheetBehavior<LinearLayout> scheduleSheetBehavior;
    private int lastSheetTop=-1, lastSheetBottom=-1;
    private int lastSettledSheetState = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED;
    private boolean sheetPaddingScheduled;
    private List<GeoPoint> pendingMapFocus, managedMapFocus;
    private int lastFramedViewport=-1;
    private float pendingMapZoom;
    private String activeRouteKey;
    private List<GeoPoint> cachedRoute = Collections.emptyList();
    private GoogleMapsRenderer googleMaps;
    private LegDirectionsPanel legPanel;
    private com.greensteps.mobile.util.MapLocationAction legGps;
    private LegDirectionsPanel.Endpoint legGpsDestination;
    private int priorLegSheetState,priorLegMapControls,priorLegCheckout;
    private ScheduleCollaboration.Poller collaborationPoller;
    private FullApiModels.ItineraryDetailResponse latestDetail;
    private boolean cloudReadOnly,cloudConflict,focusApplied;
    private Long cloudRevision;
    private String cloudAccount;
    private FullApiModels.SaveItineraryRequest pendingCloudSave;
    private FullApiModels.SaveItineraryRequest workingCloudSave;
    private ScheduleCollaboration.OwnerMutation pendingOwnerMutation;
    private static final class CloudRecovery {
        FullApiModels.SaveItineraryRequest pending,working;
        CloudRecovery(){}
        CloudRecovery(FullApiModels.SaveItineraryRequest p,FullApiModels.SaveItineraryRequest w){pending=p;working=w;}
    }
    private boolean accountMatches(){return cloudAccount!=null&&cloudAccount.equals(myId())&&new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn();}
    private boolean canManageTrip(){return pendingOwnerMutation==null&&(localDraft||(accountMatches()&&ScheduleCollaboration.isOwner(latestDetail,myId())));}
    private boolean canPayTrip(){return canManageTrip()&&!cloudConflict;}
    private void saveCloudRecovery(){
        if(cloudAccount!=null&&itineraryId!=null&&!new com.greensteps.mobile.data.local.TripHubCache(this).writeChecked("account:"+cloudAccount,"editor-recovery:"+itineraryId,new CloudRecovery(pendingCloudSave,workingCloudSave))){Toast.makeText(this,"Chưa lưu được bản khôi phục trên máy. Đừng đóng màn hình.",Toast.LENGTH_LONG).show();}
    }
    private void invalidateAccess(){
        saveCloudRecovery();
        if(cloudAccount!=null&&itineraryId!=null)new com.greensteps.mobile.data.local.TripHubCache(this).invalidateTrip("account:"+cloudAccount,itineraryId);
        loaded=false;cloudReadOnly=true;
        if(collaborationPoller!=null)collaborationPoller.stop();
        stops.clear();latestDetail=null;
        if(googleMaps!=null)googleMaps.clearRoute();
        if(!isFinishing()&&!isDestroyed()) new AlertDialog.Builder(this).setTitle("Không còn quyền truy cập")
            .setMessage("Các thay đổi chưa đồng bộ vẫn lưu riêng theo tài khoản. Mở lại sau khi được cấp quyền.")
            .setPositiveButton("Đóng",(d,w)->finish()).setCancelable(false).show();
    }
    private void focusRequestedStop(){
        if(focusApplied)return;focusApplied=true;
        String id=getIntent().getStringExtra("focus_stop_id");int day=getIntent().getIntExtra("focus_day",0);
        if(id==null&&day<=0)return;
        StopItem chosen=null;for(StopItem stop:stops)if(id!=null&&id.equals(meta(stop,"stopId"))){chosen=stop;break;}
        if(chosen!=null)activeDay=chosen.dayNumber;else if(day>0)activeDay=Math.max(1,Math.min(totalDays,day));
        refreshDayPicker();notifyStopsChanged();renderScheduleMarkersOnMap();
        if(chosen!=null&&chosen.lat!=null&&chosen.lng!=null){GeoPoint point=new GeoPoint(chosen.lat,chosen.lng);googleMaps.selectMarker(point,null);centerScheduleMap(point);}
        else {focusActiveDay();if(id!=null)Toast.makeText(this,chosen==null?"Điểm đã thay đổi hoặc không còn.":"Điểm chưa có tọa độ.",Toast.LENGTH_SHORT).show();}
    }
    private void openWorkspaceTool(Class<? extends android.app.Activity> type){
        if(!loaded||saving||dirty||cloudConflict){Toast.makeText(this,"Vui lòng lưu lịch trước.",Toast.LENGTH_SHORT).show();return;}
        startActivity(com.greensteps.mobile.data.local.TripWorkspace.intent(this,type,itineraryId,localDraft));
    }
    private boolean legOpen(){return legPanel!=null&&legPanel.isOpen();}
    private ScheduleAiAssistant.Snapshot aiSnapshot(){return new ScheduleAiAssistant.Snapshot(currentTitle,currentDestination,currentStartDate,currentEndDate,totalDays,stops);}
    private String myId(){return new com.greensteps.mobile.data.local.SessionManager(this).getUserId();}
    private boolean loaded;
    private boolean saving;
    private boolean dirty;
    private boolean queuedResave;
    private int routeVersion;
    private int detailVersion;

    private boolean paid;
    private boolean localDraft;
    private String sourceTourId;
    private String itineraryCoverUrl;
    private boolean coverLookupStarted;
    private final Map<String,String> exactStopPhotos=new HashMap<>();
    private final java.util.Set<String> requestedPhotoIds=new java.util.HashSet<>();
    private final com.google.gson.Gson draftGson = new com.google.gson.Gson();
    private Runnable afterCloudLogin;
    private final androidx.activity.result.ActivityResultLauncher<Intent> cloudLogin =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                Runnable next = afterCloudLogin;
                afterCloudLogin = null;
                if (next != null && result.getResultCode() == RESULT_OK
                        && new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) next.run();
            });
    private final androidx.activity.result.ActivityResultLauncher<String[]> coverPicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || !canEditSchedule() || itineraryId == null) return;
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    getSharedPreferences("greensteps_trip_covers", MODE_PRIVATE).edit().putString(itineraryId,uri.toString()).apply();
                    loadCover();
                    Toast.makeText(this, "Ảnh bìa đã lưu trên thiết bị", Toast.LENGTH_SHORT).show();
                } catch (SecurityException e) {
                    Toast.makeText(this,"Không lưu được quyền đọc ảnh.",Toast.LENGTH_SHORT).show();
                }
            });
    private int locatingStopIndex = -1;
    private StopItem locatingStop;
    private StopItem pendingInsertAfter;
    private boolean pendingMapInsertion;
    private int previousMapSheetState;
    private MapLocationAction mapLocationAction;
    private com.google.android.material.snackbar.Snackbar undoBar;
    private boolean compactCover;
    private StopItem dragStop;
    private ArrayList<StopItem> dragOriginal;
    private View pressedDragHandle;
    private boolean dragMoved;
    private float dragStartX, dragStartY, dragY;
    private boolean dragGestureCancelled;
    private long lastDragSwap;
    private final Runnable dragAutoScroll = new Runnable() {
        @Override public void run() {
            if (dragStop == null || !dragMoved || isFinishing()) return;
            int[] position = new int[2];
            binding.panelScheduleList.getLocationOnScreen(position);
            float top=position[1], bottom=top+binding.panelScheduleList.getHeight(), edge=sheetDp(76);
            float delta=dragY<top+edge?-(top+edge-dragY):dragY>bottom-edge?dragY-(bottom-edge):0;
            int amount=(int)Math.max(-sheetDp(18),Math.min(sheetDp(18),delta/5));
            if(amount!=0)binding.panelScheduleList.scrollBy(0,amount);
            moveDraggedStop();
            binding.panelScheduleList.postOnAnimation(this);
        }
    };
    private String activeMapCategory = "all";

    private final List<StopItem> stops = new ArrayList<>();
    private final List<FullApiModels.MapPlaceItem> popularPlaces = new ArrayList<>();
    private final List<FullApiModels.MapPlaceItem> searchPins = new ArrayList<>();
    private RecyclerView.Adapter<StopVH> stopAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName());

        binding = ActivityScheduleEditorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        itineraryId = getIntent().getStringExtra("id");
        localDraft = getIntent().getBooleanExtra("local_draft", false);if(!localDraft)cloudAccount=myId();
        sourceTourId = getIntent().getStringExtra("source_tour_id");
        if (savedInstanceState != null) {
            activeDay = savedInstanceState.getInt("schedule_active_day", 1);
            lastSettledSheetState = savedInstanceState.getInt("schedule_sheet_state", lastSettledSheetState);
        }
        String title = getIntent().getStringExtra("title");
        if (title != null && !title.isEmpty()) currentTitle = title;
        binding.btnBack.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                if(legPanel!=null&&legPanel.close())return;
                if(dragStop!=null){finishStopDrag(false); return;}
                if(locatingStop!=null || pendingMapInsertion){cancelMapEdit(true);return;}
                if(binding.btnClearSearchPins.getVisibility()==View.VISIBLE){
                    binding.btnClearSearchPins.performClick();return;
                }
                if(binding.mapCategoryScroller.getVisibility()==View.VISIBLE){
                    binding.btnMapFilters.performClick();return;
                }
                if(scheduleSheetBehavior!=null && scheduleSheetBehavior.getState()==com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED){
                    scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
                    return;
                }
                finish();
            }
        });
        binding.tvSchedTitle.setText("Chỉnh sửa lịch trình");
        binding.editorCoverTitle.setText(currentTitle);
        binding.btnEditorShare.setOnClickListener(v -> shareItinerary());
        binding.tvScheduleSaveState.setOnClickListener(v->{
            if(pendingOwnerMutation!=null){showOwnerRetry();return;}
            if(cloudConflict)showCloudConflict();else if(dirty&&!saving&&loaded){if(pendingCloudSave!=null)sendPendingCloudSave();else persistStopsToServer("Đã lưu lịch trình.");}
            else if(!loaded&&!saving)loadDetail();
        });
        binding.btnEditorCover.setOnClickListener(v -> { if (canEditSchedule()) coverPicker.launch(new String[]{"image/*"}); });
        binding.btnEditorInvite.setOnClickListener(v -> {
            if(pendingOwnerMutation!=null){showOwnerRetry();return;}
            if(localDraft||latestDetail==null)openInviteDialog();
            else if(cloudRevision!=null)ScheduleCollaboration.showMembers(this,latestDetail,myId(),this::openInviteDialog,()->{if(!dirty&&!saving)loadDetail();},this::beginOwnerMutation);
            else Toast.makeText(this,"Chưa hỗ trợ cộng tác an toàn trên máy chủ này.",Toast.LENGTH_LONG).show();
        });
        binding.btnAskItineraryAi.setOnClickListener(v->openItineraryAi());
        binding.btnEditorSearch.setOnClickListener(v -> openMapInsertion(null));
        binding.btnAddDay.setVisibility(View.GONE);

        // Use Esri World Street Map (no OSM block / no API key watermark)
        binding.mapSchedule.setTileSource(EsriTileSource.create());
        binding.mapSchedule.setMultiTouchControls(true);
        binding.mapSchedule.getController().setZoom(13.0);
        binding.mapSchedule.getController().setCenter(new GeoPoint(11.9404, 108.4583));
        googleMaps = new GoogleMapsRenderer(this, binding.mapSchedule, 106, 110, 4);
        googleMaps.initialCamera(new GeoPoint(11.9404, 108.4583), 13f);
        googleMaps.setMapClick(this::locateStopAt);
        googleMaps.setGestureStarted(() -> {
            pendingMapFocus = null;
            managedMapFocus = null;
        });

        mapLocationAction=new MapLocationAction(this, point -> {
            pendingMapFocus=null;managedMapFocus=null;
            googleMaps.showMyLocation();
            googleMaps.center(point,true);
        });
        binding.btnMapLocateMe.setOnClickListener(v->mapLocationAction.locate());
        setupMapOverlayControls();
        setupScheduleSheet();
        legGps=new com.greensteps.mobile.util.MapLocationAction(this,point->{
            if(!legOpen()||legGpsDestination==null)return;
            googleMaps.showMyLocation();pendingMapFocus=null;managedMapFocus=null;
            googleMaps.bounds(java.util.List.of(point,legGpsDestination.point()),sheetDp(28),true,16f);
        });
        legPanel=new LegDirectionsPanel(this,binding.scheduleSheet,new View[]{binding.editorDayHeader,binding.panelScheduleList},new LegDirectionsPanel.Callback(){
            @Override public void onOpened(View header){
                priorLegSheetState=lastSettledSheetState;priorLegMapControls=binding.editorMapControls.getVisibility();priorLegCheckout=binding.bottomCheckoutBar.getVisibility();
                binding.editorMapControls.setVisibility(View.GONE);binding.bottomCheckoutBar.setVisibility(View.GONE);
                header.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(legOpen()&&b-t>0)scheduleSheetBehavior.setPeekHeight(b-t+sheetDp(4));});
                scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
            }
            @Override public void onRoute(List<GeoPoint> path,LegDirectionsPanel.Endpoint from,LegDirectionsPanel.Endpoint to){
                legGpsDestination=null;googleMaps.setFocusedLeg(from.point(),to.point());
                if(path.isEmpty()){googleMaps.clearRoute();requestMapFocus(java.util.List.of(from.point(),to.point()),16f);}
                else {googleMaps.setRoute(path,0xff08785a,9f);requestMapFocus(path,16f);}
            }
            @Override public void onLocate(LegDirectionsPanel.Endpoint destination){legGpsDestination=destination;legGps.locate();}
            @Override public void onClose(){
                legGpsDestination=null; googleMaps.setFocusedLeg(null,null);binding.editorMapControls.setVisibility(priorLegMapControls);binding.bottomCheckoutBar.setVisibility(priorLegCheckout);
                if(binding.editorDayHeader.getHeight()>0)scheduleSheetBehavior.setPeekHeight(binding.editorDayHeader.getHeight()+sheetDp(4));
                scheduleSheetBehavior.setState(isSettledSheetState(priorLegSheetState)?priorLegSheetState:com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
                if(cachedRoute.size()>=2)googleMaps.setRoute(cachedRoute,0xff055e44,7f);else googleMaps.clearRoute();focusActiveDay();
            }
        });
        collaborationPoller=new ScheduleCollaboration.Poller(this,()->localDraft?null:itineraryId,()->aiSnapshot().fingerprint(),
            ()->loaded&&!dirty&&!saving&&!cloudConflict&&pendingOwnerMutation==null&&!localDraft&&accountMatches()&&hasWindowFocus()&&dragStop==null&&locatingStop==null&&!pendingMapInsertion&&!legOpen(),
            detail->{if(!accountMatches()){invalidateAccess();return;}cacheAndApply(detail);});
        collaborationPoller.onForbidden(this::invalidateAccess);

        stopAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public StopVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new StopVH(ItemScheduleStopBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull StopVH holder, int position) {
                int originalPosition = stopIndexAt(position);
                if (originalPosition < 0) return;
                StopItem s = stops.get(originalPosition);
                holder.b.tvStopIndex.setText(String.valueOf(position + 1));
                holder.b.tvStopTimeDay.setText(FormatUtils.safeText(s.time,"09:00"));
                holder.b.tvStopDayLabel.setText(activeDay==0 ? s.day : "");
                holder.b.tvStopDayLabel.setVisibility(activeDay==0 ? View.VISIBLE : View.GONE);
                holder.b.tvStopTimeDay.setContentDescription("Chỉnh giờ " + s.title);
                holder.b.tvStopTimeDay.setOnClickListener(v -> { int idx=stopIndexAt(holder.getBindingAdapterPosition());
                    if(idx>=0 && canEditSchedule())openEditStopTimeDialog(idx); });
                holder.b.tvStopTitle.setText(FormatUtils.safeText(s.title, "Hoạt động #" + (position + 1)));
                String rating=meta(s,"rating","rating_score");
                String address=FormatUtils.safeText(s.location, currentDestination);
                holder.b.tvStopMeta.setText((rating.isEmpty()?"":"★ "+rating+" · ")+"⌖ "+address);
                holder.b.tvStopType.setText(stopTypeLabel(s));
                String serviceRef=meta(s,"service_id","serviceId","greenServiceId");
                String serviceDate=com.greensteps.mobile.data.model.ItineraryServiceLink.exactDay(currentStartDate,s.dayNumber);
                if(com.greensteps.mobile.data.model.ItineraryServiceLink.exactId(serviceRef)){
                    var linked=new com.greensteps.mobile.data.local.ItineraryServiceOrderStore(ScheduleEditorActivity.this).lookup(itineraryId,serviceRef,serviceDate);
                    holder.b.tvStopType.setText(stopTypeLabel(s)+(linked==null?" \u00b7 Ki\u1ec3m tra \u0111\u1eb7t ri\u00eang":" \u00b7 \u0110\u00e3 c\u00f3 m\u00e3 \u0111\u01a1n"));
                }
                String image=stopPhoto(s);
                com.bumptech.glide.Glide.with(ScheduleEditorActivity.this)
                    .load(image.isEmpty() ? null : image)
                    .placeholder(R.drawable.gs_hills).error(R.drawable.gs_hills).centerCrop().into(holder.b.ivStopPhoto);
                boolean editable=canEditSchedule();
                String price=s.cost>0?FormatUtils.money(s.cost):"Chưa có giá";
                holder.b.tvStopPrice.setText(price+(editable?"  ✎":""));
                holder.b.tvStopPrice.setContentDescription("Chi phí dự kiến điểm "+s.title+". "+price);
                holder.b.tvStopPrice.setMinimumHeight(sheetDp(editable?48:32));
                holder.b.tvStopPrice.setOnClickListener(editable?v->{if(canEditSchedule())openEditStopCost(s);}:null);
                holder.b.tvStopPrice.setClickable(editable);
                holder.b.tvStopMeta.setContentDescription("Vị trí "+s.title+". "+address);
                holder.b.tvStopMeta.setMinimumHeight(sheetDp(48));
                holder.b.tvStopMeta.setOnClickListener(v->openLocationOptions(s));
                String note=readNote(s);
                holder.b.tvStopNote.setVisibility(note.isEmpty()&&!editable?View.GONE:View.VISIBLE);
                holder.b.tvStopNote.setText(note.isEmpty()?"＋ Ghi chú":note+(editable?"  ✎":""));
                holder.b.tvStopNote.setMinimumHeight(sheetDp(editable?48:32));
                holder.b.tvStopNote.setOnClickListener(editable?v->{if(canEditSchedule())openEditStopNote(s);}:null);
                holder.b.tvStopNote.setClickable(editable);
                holder.b.btnStopDelete.setOnClickListener(v -> {
                    int idx=stops.indexOf(s);
                    if(idx>=0)openStopActionSheet(idx);
                });
                holder.b.stopRow.setOnClickListener(v -> {
                    int idx=stops.indexOf(s);
                    if(idx>=0)openStopActionSheet(idx);
                });
                boolean hasLeg=originalPosition+1<stops.size()&&stops.get(originalPosition+1).dayNumber==s.dayNumber;
                holder.b.btnStopDirections.setVisibility(hasLeg?View.VISIBLE:View.GONE);
                holder.b.btnStopDirections.setContentDescription("Chỉ đường đến điểm tiếp theo từ "+s.title);
                holder.b.btnStopDirections.setOnClickListener(v->{
                    int idx=stops.indexOf(s);
                    if(idx>=0&&idx+1<stops.size()&&stops.get(idx+1).dayNumber==s.dayNumber)
                        openLegDirectionsDialog(idx,idx+1);
                });
                holder.b.btnAddAfterStop.setVisibility(editable?View.VISIBLE:View.GONE);
                holder.b.btnAddAfterStop.setOnClickListener(v->{if(canEditSchedule())openAddStopPicker(s);});
                holder.b.btnStopDrag.setVisibility(editable?View.VISIBLE:View.GONE);
                holder.b.btnStopDrag.setOnTouchListener((v,event)->handleStopDragTouch(s,v,event));
                holder.b.btnStopDrag.setOnClickListener(v->{int idx=stops.indexOf(s);if(idx>=0&&canEditSchedule())openStopActionSheet(idx);});
                holder.b.stopRow.setAlpha(dragStop==s&&dragMoved?.82f:1f);
                holder.b.stopRow.setElevation(dragStop==s&&dragMoved?sheetDp(6):0);
            }

            @Override
            public int getItemCount() {
                return visibleStopIndices().size();
            }
        };

        binding.rvScheduleStops.setLayoutManager(new LinearLayoutManager(this));
        binding.rvScheduleStops.setAdapter(stopAdapter);
        binding.rvScheduleStops.setNestedScrollingEnabled(false);


        binding.btnToggleMapView.setOnClickListener(v -> {
            boolean showMap = scheduleSheetBehavior.getState() == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                    || scheduleSheetBehavior.getState() == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED;
            toggleMapMode(showMap);
        });
        binding.btnAddStop.setOnClickListener(v -> openAddStopPicker(null));
        binding.btnAddDay.setEnabled(false);
        binding.btnSortDay.setEnabled(false);
        installPlanningTools();installInlineSuggestion();
        binding.btnOptimizeDay.setOnClickListener(v -> optimizeDayRoute());
        binding.btnAddDay.setOnClickListener(v -> {
            if (!canEditSchedule() || totalDays >= 30) return;
            activeDay = ++totalDays;
            persistStopsToServer("Đã thêm ngày " + activeDay);
        });
        binding.btnSortDay.setOnClickListener(v -> {
            if (!canEditSchedule()) return;
            ArrayList<StopItem> sorted = new ArrayList<>();
            List<Integer> indices = visibleStopIndices();
            for (int index : indices) sorted.add(stops.get(index));
            sorted.sort(java.util.Comparator.comparingInt((StopItem s) -> s.dayNumber)
                    .thenComparing(s -> s.time == null ? "99:99" : s.time));
            for (int i=0; i<indices.size(); i++) stops.set(indices.get(i), sorted.get(i));
            persistStopsToServer("Đã sắp xếp hoạt động theo giờ.");
        });

        binding.btnCloneSched.setOnClickListener(v -> {
            if (itineraryId == null) return;
            if (localDraft) {
                previewLocalClone();
                return;
            }
            ApiClient.get(this).cloneItinerary(itineraryId).enqueue(new ToastCallback("Đã nhân bản lịch trình!"));
        });

        binding.btnJoinSched.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Tham gia chuyến đi")
            .setMessage("Mở liên kết mời bảo mật được gửi cho tài khoản của bạn trong trình duyệt. Không thể tham gia bằng mã lịch đơn thuần.")
            .setPositiveButton("Đóng",null).show());
        binding.btnInviteCollab.setOnClickListener(v -> openInviteDialog());
        binding.btnPayScheduleWallet.setEnabled(false);
        binding.btnAddStop.setEnabled(false);
        binding.btnPayScheduleWallet.setOnClickListener(v -> {
            if (!loaded || itineraryId == null) return;
            openDepositPreview();
        });
        loadDetail();
        loadPopularMapPlaces();
    }

    private static final java.util.concurrent.ExecutorService CLONE_IO=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread thread=new Thread(r,"local-trip-clone");thread.setDaemon(true);return thread;});
    private boolean cloneBusy;
    private boolean cloneActivityCurrent(String source){
        return !isFinishing()&&!isDestroyed()&&localDraft&&java.util.Objects.equals(itineraryId,source)&&
            getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED);
    }
    private void cloneButtonBusy(boolean busy){
        cloneBusy=busy;
        if(!isFinishing()&&!isDestroyed()&&binding!=null&&localDraft)binding.btnCloneSched.setEnabled(!busy&&!saving);
    }
    private void previewLocalClone(){
        if(cloneBusy)return;
        if(!loaded||dirty||saving||dragStop!=null){Toast.makeText(this,"L\u01b0u v\u00e0 t\u1ea3i xong l\u1ecbch tr\u00ecnh tr\u01b0\u1edbc khi t\u1ea1o b\u1ea3n sao.",Toast.LENGTH_LONG).show();return;}
        String source=itineraryId;
        var store=new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
        cloneButtonBusy(true);
        CLONE_IO.execute(()->{
            var preview=store.previewLocalClone(source);
            runOnUiThread(()->{
                cloneButtonBusy(false);
                if(!cloneActivityCurrent(source))return;
                if(preview==null){Toast.makeText(this,"Kh\u00f4ng t\u1ea1o \u0111\u01b0\u1ee3c b\u1ea3n sao: l\u1ecbch ch\u01b0a h\u1ee3p l\u1ec7 ho\u1eb7c kh\u00f4ng c\u00f2n quy\u1ec1n truy c\u1eadp.",Toast.LENGTH_LONG).show();return;}
                android.widget.LinearLayout panel=new android.widget.LinearLayout(this);panel.setOrientation(android.widget.LinearLayout.VERTICAL);panel.setPadding(sheetDp(22),sheetDp(6),sheetDp(22),sheetDp(8));
                android.widget.TextView info=new android.widget.TextView(this);info.setTextSize(15);
                info.setText(preview.copyTitle+"\n"+preview.days+" ng\u00e0y \u2022 "+preview.stops+" \u0111i\u1ec3m d\u1eebng"+"\n\n"+
                    "Gi\u1eef \u0111i\u1ec3m \u0111\u1ebfn, th\u1ee9 t\u1ef1, gi\u1edd, ghi ch\u00fa, chi ph\u00ed d\u1ef1 ki\u1ebfn, t\u1ecda \u0111\u1ed9 v\u00e0 tham chi\u1ebfu d\u1ecbch v\u1ee5 trong k\u1ebf ho\u1ea1ch. T\u1ea1o m\u00e3 l\u1ecbch v\u00e0 m\u00e3 \u0111i\u1ec3m d\u1eebng m\u1edbi."+"\n\n"+
                    "Kh\u00f4ng sao ch\u00e9p \u0111\u01a1n \u0111\u1eb7t ch\u1ed7, thanh to\u00e1n, th\u00e0nh vi\u00ean, ti\u1ebfn \u0111\u1ed9, nh\u1eafc l\u1ecbch, checklist, chi ti\u00eau, nh\u1eadt k\u00fd, t\u00e0i li\u1ec7u ho\u1eb7c \u1ea3nh ri\u00eang t\u1eeb th\u01b0 vi\u1ec7n."+"\n\n"+
                    (preview.accountPrivate?"B\u1ea3n sao v\u1eabn ch\u1ec9 thu\u1ed9c t\u00e0i kho\u1ea3n hi\u1ec7n t\u1ea1i tr\u00ean m\u00e1y.":"B\u1ea3n sao l\u00e0 l\u1ecbch ri\u00eang tr\u00ean thi\u1ebft b\u1ecb; kh\u00f4ng \u0111\u1ed3ng b\u1ed9 l\u00ean t\u00e0i kho\u1ea3n."));
                info.setTextColor(getColor(R.color.gs_text_primary));panel.addView(info);
                android.widget.CheckBox dates=new android.widget.CheckBox(this);dates.setText("Gi\u1eef ng\u00e0y \u0111i / v\u1ec1 g\u1ed1c");dates.setChecked(true);
                if(!preview.hasDates){dates.setChecked(false);dates.setEnabled(false);}
                else dates.setText("Gi\u1eef ng\u00e0y \u0111i / v\u1ec1 g\u1ed1c: "+(preview.startDate==null||preview.startDate.isEmpty()?"Ch\u01b0a x\u00e1c \u0111\u1ecbnh":preview.startDate)+" \u2192 "+(preview.endDate==null||preview.endDate.isEmpty()?"Ch\u01b0a x\u00e1c \u0111\u1ecbnh":preview.endDate));
                panel.addView(dates);
                android.widget.ScrollView previewScroll=new android.widget.ScrollView(this);previewScroll.addView(panel);
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("T\u1ea1o b\u1ea3n sao l\u1ecbch tr\u00ecnh?")
                    .setView(previewScroll).setNegativeButton("H\u1ee7y",null).setPositiveButton("T\u1ea1o b\u1ea3n sao",(dialog,w)->{
                        if(!cloneActivityCurrent(source)||dirty||saving||cloneBusy)return;
                        cloneButtonBusy(true);boolean keepDates=dates.isChecked();
                        CLONE_IO.execute(()->{
                            var copy=store.cloneFromPreview(preview,keepDates);
                            runOnUiThread(()->{
                                cloneButtonBusy(false);
                                if(!cloneActivityCurrent(source))return;
                                if(copy==null){Toast.makeText(this,"L\u1ecbch ho\u1eb7c phi\u00ean truy c\u1eadp \u0111\u00e3 thay \u0111\u1ed5i. Ch\u01b0a t\u1ea1o b\u1ea3n sao; h\u00e3y th\u1eed l\u1ea1i.",Toast.LENGTH_LONG).show();return;}
                                if(!store.canOpenClone(preview,copy.id)){Toast.makeText(this,"B\u1ea3n sao \u0111\u00e3 l\u01b0u trong \u0111\u00fang ph\u1ea1m vi t\u00e0i kho\u1ea3n; h\u00e3y m\u1edf l\u1ea1i t\u1eeb danh s\u00e1ch.",Toast.LENGTH_LONG).show();return;}
                                startActivity(new Intent(this,ScheduleEditorActivity.class).putExtra("id",copy.id).putExtra("title",copy.name).putExtra("local_draft",true));
                            });
                        });
                    }).show();
            });
        });
    }

    private void openDepositPreview() {
        if(!loaded)return;
        List<com.greensteps.mobile.data.model.ItineraryCostPreview.Line> lines=new ArrayList<>();
        for(StopItem stop:stops)lines.add(com.greensteps.mobile.data.model.ItineraryCostPreview.from("Ng\u00e0y "+stop.dayNumber+" \u00b7 "+stop.title,stop.cost,draftGson.toJsonTree(stop.metadata).getAsJsonObject()));
        ItineraryBudgetPanel.show(this,currentTitle,currentDestination,totalDays,lines,(!dirty&&!saving&&!paid&&canPayTrip())?guests->openPartnerServices(guests):null);
    }

    private void openItineraryAi(){
        if(!canEditSchedule())return;
        ScheduleAiAssistant.show(this,this::aiSnapshot,proposal->{
            if(!canEditSchedule())return;
            ScheduleAiAssistant.Snapshot old=aiSnapshot();int oldDay=activeDay;
            stops.clear();stops.addAll(proposal.stops());totalDays=proposal.days();
            if(proposal.startDate()!=null&&proposal.endDate()!=null){currentStartDate=proposal.startDate();currentEndDate=proposal.endDate();}
            activeDay=Math.min(totalDays,Math.max(1,activeDay));
            persistStopsToServer("\u0110\u00e3 \u00e1p d\u1ee5ng l\u1ecbch tr\u00ecnh AI.");
            showUndo("\u0110\u00e3 \u00e1p d\u1ee5ng l\u1ecbch tr\u00ecnh AI",()->{if(!canEditSchedule())return;stops.clear();stops.addAll(old.stops());totalDays=old.days();currentStartDate=old.startDate();currentEndDate=old.endDate();activeDay=oldDay;persistStopsToServer("\u0110\u00e3 ho\u00e0n t\u00e1c");});
        },this::showTimeConflicts);
    }

    private void openPartnerServices(int guests){
        if(dirty||saving||paid||!canPayTrip()||!loaded)return;
        List<StopItem> candidates=new ArrayList<>();List<String> labels=new ArrayList<>();
        java.util.HashSet<String> seen=new java.util.HashSet<>();
        var links=new com.greensteps.mobile.data.local.ItineraryServiceOrderStore(this);
        for(StopItem stop:stops){
            String id=meta(stop,"service_id","serviceId","greenServiceId");
            if(!com.greensteps.mobile.data.model.ItineraryServiceLink.exactId(id)||!seen.add(stop.dayNumber+":"+id))continue;
            String date=com.greensteps.mobile.data.model.ItineraryServiceLink.exactDay(currentStartDate,stop.dayNumber);
            var existing=links.lookup(itineraryId,id,date);
            candidates.add(stop);labels.add("Ng\u00e0y "+stop.dayNumber+(date==null?"":" \u00b7 "+date)+" \u00b7 "+stop.title+"\n"+
                    (existing==null?"Ki\u1ec3m tra gi\u00e1 v\u00e0 ch\u1ed7 tr\u1ed1ng":"C\u00f3 m\u00e3 \u0111\u01a1n \u00b7 xem tr\u1ea1ng th\u00e1i"));
        }
        if(candidates.isEmpty()){
            new AlertDialog.Builder(this).setTitle("Ch\u01b0a c\u00f3 d\u1ecbch v\u1ee5 li\u00ean k\u1ebft")
                .setMessage("Ch\u1ecdn d\u1ecbch v\u1ee5 t\u1eeb danh m\u1ee5c c\u00f3 m\u00e3 x\u00e1c th\u1ef1c. \u0110i\u1ec3m t\u1ef1 t\u00fac kh\u00f4ng thu ti\u1ec1n qua app.")
                .setPositiveButton("Quay l\u1ea1i",null).show();return;
        }
        new AlertDialog.Builder(this).setTitle("\u0110\u1eb7t ri\u00eang t\u1eebng d\u1ecbch v\u1ee5")
            .setItems(labels.toArray(new String[0]),(d,w)->openPartnerService(candidates.get(w),guests))
            .setNegativeButton("Quay l\u1ea1i",null).show();
    }

    private void openPartnerService(StopItem stop,int guests){
        if(dirty||saving||paid||!canPayTrip()||!loaded)return;
        String id=meta(stop,"service_id","serviceId","greenServiceId");
        if(!com.greensteps.mobile.data.model.ItineraryServiceLink.exactId(id))return;
        String date=com.greensteps.mobile.data.model.ItineraryServiceLink.exactDay(currentStartDate,stop.dayNumber);
        var existing=new com.greensteps.mobile.data.local.ItineraryServiceOrderStore(this).lookup(itineraryId,id,date);
        if(existing!=null){
            var session=new com.greensteps.mobile.data.local.SessionManager(this);
            if(session.isLoggedIn()){startActivity(new Intent(this,BookingDetailActivity.class).putExtra("bookingId",existing.bookingId()));return;}
            for(var receipt:new com.greensteps.mobile.data.local.GuestReceiptStore(this).list())if(existing.bookingId().equals(receipt.id())){
                if(receipt.managementCapability()!=null&&!receipt.managementCapability().isBlank()){
                    startActivity(new Intent(this,GuestOrderManagementActivity.class).putExtra("bookingId",receipt.id()).putExtra("managementCapability",receipt.managementCapability()));return;
                }
            }
            startActivity(new Intent(this,TripHubActivity.class));return;
        }
        if(!com.greensteps.mobile.data.model.ItineraryServiceLink.futureOrToday(date)){
            new AlertDialog.Builder(this).setTitle("Ch\u1ecdn ng\u00e0y chuy\u1ebfn \u0111i")
                .setMessage("D\u1ecbch v\u1ee5 ph\u1ea3i c\u00f3 ng\u00e0y s\u1eed d\u1ee5ng th\u1ef1c t\u1ebf. C\u1eadp nh\u1eadt ng\u00e0y l\u1ecbch tr\u00ecnh tr\u01b0\u1edbc khi \u0111\u1eb7t.")
                .setNegativeButton("H\u1ee7y",null).setPositiveButton("S\u1eeda ng\u00e0y",(d,w)->editTripDates()).show();return;
        }
        var loading=new AlertDialog.Builder(this).setTitle("\u0110ang ki\u1ec3m tra danh m\u1ee5c").setMessage("X\u00e1c minh d\u1ecbch v\u1ee5 v\u00e0 gi\u00e1 t\u1eeb m\u00e1y ch\u1ee7.").setNegativeButton("H\u1ee7y",null).create();
        var call=ApiClient.get(this).getServiceById(id);
        loading.setOnCancelListener(d->call.cancel());
        loading.show();loading.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{call.cancel();loading.dismiss();});
        call.enqueue(new Callback<com.greensteps.mobile.data.model.CatalogItem>(){
            public void onResponse(Call<com.greensteps.mobile.data.model.CatalogItem> c,Response<com.greensteps.mobile.data.model.CatalogItem> r){
                if(isDestroyed()||isFinishing()||!loading.isShowing()||c.isCanceled())return;
                loading.dismiss();
                var item=r.body();
                if(!r.isSuccessful()||!com.greensteps.mobile.data.model.ItineraryServiceLink.confirmedPartner(id,item)){
                    new AlertDialog.Builder(ScheduleEditorActivity.this).setTitle("Ch\u01b0a th\u1ec3 \u0111\u1eb7t qua app")
                        .setMessage("Ch\u1ec9 h\u1ed7 tr\u1ee3 \u0111i\u1ec3m tham quan ho\u1eb7c ph\u00f2ng l\u01b0u tr\u00fa c\u1ee7a \u0111\u1ed1i t\u00e1c \u0111\u00e3 x\u00e1c minh. D\u1ecbch v\u1ee5 \u0103n u\u1ed1ng, xe v\u00e0 \u0111i\u1ec3m t\u1ef1 t\u00fac c\u1ea7n ki\u1ec3m tra ti\u00eang; ch\u01b0a t\u1ea1o \u0111\u01a1n.")
                        .setPositiveButton("D\u00f3ng",null).show();return;
                }
                item.isTour=false;
                if(item.isLodging()) {
                    var rooms=item.currentData.roomList().stream().filter(room->room!=null&&room.bookable()&&room.nightlyPrice()>0).collect(java.util.stream.Collectors.toList());
                    String[] choices=rooms.stream().map(room->room.name+" \u00b7 "+FormatUtils.money(room.nightlyPrice())+"/\u0111\u00eam \u00b7 "+room.capacity()+" kh\u00e1ch/ph\u00f2ng").toArray(String[]::new);
                    new AlertDialog.Builder(ScheduleEditorActivity.this).setTitle("Ch\u1ecdn lo\u1ea1i ph\u00f2ng \u2013 "+item.getDisplayTitle())
                        .setItems(choices,(d,w)->launchPartnerCheckout(item,date,guests,rooms.get(w).id)).setNegativeButton("H\u1ee7y",null).show();
                } else launchPartnerCheckout(item,date,guests,null);
            }
            public void onFailure(Call<com.greensteps.mobile.data.model.CatalogItem> c,Throwable t){
                if(isDestroyed()||isFinishing()||!loading.isShowing()||c.isCanceled())return;
                loading.dismiss();Toast.makeText(ScheduleEditorActivity.this,"Ch\u01b0a x\u00e1c minh \u0111\u01b0\u1ee3c d\u1ecbch v\u1ee5. Ki\u1ec3m tra m\u1ea1ng v\u00e0 th\u1eed l\u1ea1i.",Toast.LENGTH_LONG).show();
            }
        });
    }

    private void launchPartnerCheckout(com.greensteps.mobile.data.model.CatalogItem item,String date,int guests,String roomId){
        if(!com.greensteps.mobile.data.model.ItineraryServiceLink.futureOrToday(date))return;
        Intent i=new Intent(this,BookingCheckoutActivity.class).putExtra("item",item)
            .putExtra("itinerary_service_booking",true).putExtra("itinerary_service_trip",itineraryId)
            .putExtra("initial_date",date).putExtra("initial_guests",guests);
        if(roomId!=null)i.putExtra("room_id",roomId);
        startActivity(i);
    }

    private void openNativeCheckout(int guests) {
        if (paid || !canPayTrip() || dirty || saving || !loaded || itineraryId==null) return;
        if(com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT){startActivity(new Intent(this,BundleCartActivity.class));return;}
        var item=new com.greensteps.mobile.data.model.CatalogItem();
        item.id=itineraryId;item.title=currentTitle;item.destination=currentDestination;item.type="itinerary";item.isTour=true;
        startActivity(new Intent(this,BookingCheckoutActivity.class).putExtra("item",item)
                .putExtra("itinerary_checkout",true).putExtra("initial_guests",guests).putExtra("initial_date",currentStartDate)
                .putExtra("local_itinerary_checkout",localDraft).putExtra("source_tour_id",sourceTourId));
    }

    private void withCloudDraft(Runnable action) {
        if (!localDraft) { action.run(); return; }
        if (dirty || saving || !loaded) return;
        if (!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) {
            afterCloudLogin = () -> withCloudDraft(action);
            cloudLogin.launch(new Intent(this, AuthActivity.class));
            return;
        }
        new AlertDialog.Builder(this).setTitle("Đồng bộ lịch trình?")
                .setMessage("Lưu bản nháp vào tài khoản để dùng tính năng trực tuyến. Các thay đổi trên máy vẫn được giữ.")
                .setNegativeButton("Hủy",null)
                .setPositiveButton("Đồng bộ", (d,w) -> syncLocalDraft(action)).show();
    }

    private void syncLocalDraft(Runnable action) {
        if (!localDraft || dirty || saving) return;
        var store = new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
        var request = store.load(itineraryId);
        if (request == null) return;
        final String syncAccount=myId();if(syncAccount==null||syncAccount.isBlank())return;
        request.opId=java.util.UUID.nameUUIDFromBytes((syncAccount+":"+request.id).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        saving = true;
        binding.btnPayScheduleWallet.setEnabled(false);
        binding.btnAddStop.setEnabled(false);
        binding.btnCloneSched.setEnabled(false);
        binding.btnJoinSched.setEnabled(false);
        binding.btnInviteCollab.setEnabled(false);
        ApiClient.get(this).saveItinerary(request).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                    @NonNull Response<BookingModels.BasicResponse> response) {
                boolean ok = response.isSuccessful() && response.body() != null && response.body().success;
                if(ok && syncAccount.equals(myId())){
                    String returned=response.body().itineraryId==null?request.id:response.body().itineraryId;
                    if(!store.markCheckoutSynced(request.id,returned,syncAccount)){
                        if(!isDestroyed()&&!isFinishing()){finishSync(false);Toast.makeText(ScheduleEditorActivity.this,"Đã có bản trên máy chủ nhưng chưa ghi được liên kết trên máy. Bản nháp vẫn còn; không tự tải lên lại.",Toast.LENGTH_LONG).show();}
                        return;
                    }
                }else if(ok){if(!isDestroyed()&&!isFinishing())finishSync(false);return;}
                if (isDestroyed() || isFinishing()) return;
                finishSync(ok);
                if (ok) {
                    localDraft = false;cloudAccount=myId();cloudRevision=response.body().revision;
                    if (response.body().itineraryId != null && !response.body().itineraryId.isEmpty())
                        itineraryId = response.body().itineraryId;
                    getIntent().putExtra("local_draft", false).putExtra("id", itineraryId);
                    loadDetail();action.run();
                }
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable error) {
                if (!isDestroyed() && !isFinishing()) finishSync(false);
            }
            private void finishSync(boolean ok) {
                saving = false;
                binding.btnPayScheduleWallet.setEnabled(true);
                binding.btnAddStop.setEnabled(true);
                binding.btnCloneSched.setEnabled(true);
                binding.btnJoinSched.setEnabled(true);
                binding.btnInviteCollab.setEnabled(true);
                if (!ok) Toast.makeText(ScheduleEditorActivity.this,
                        "Chưa đồng bộ được. Bản nháp trên máy vẫn còn.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setupMapOverlayControls() {
        binding.btnMapSearch.setOnClickListener(v -> runMapHybridSearch());
        binding.btnMapFilters.setOnClickListener(v->{
            boolean show=binding.mapCategoryScroller.getVisibility()!=View.VISIBLE;
            binding.mapCategoryScroller.setVisibility(show?View.VISIBLE:View.GONE);
            binding.btnMapFilters.setContentDescription(show?"Ẩn bộ lọc":"Bộ lọc địa điểm");
            binding.btnMapFilters.setSelected(show);
            scheduleSheetPadding();
        });
        binding.etMapSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runMapHybridSearch();
                return true;
            }
            return false;
        });

        binding.btnClearSearchPins.setOnClickListener(v -> {
            mapSearchVersion++;
            searchPins.clear();
            binding.etMapSearch.setText("");
            binding.btnClearSearchPins.setVisibility(View.GONE);
            renderScheduleMarkersOnMap();
            focusActiveDay();
        });

        binding.btnCancelLocate.setOnClickListener(v -> {
            cancelMapEdit(true);
        });

        binding.chipGroupMapCat.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipMapAttraction) activeMapCategory = "attraction";
            else if (id == R.id.chipMapDining) activeMapCategory = "dining";
            else if (id == R.id.chipMapCafe) activeMapCategory = "cafe";
            else if (id == R.id.chipMapLodging) activeMapCategory = "lodging";
            else if (id == R.id.chipMapTransport) activeMapCategory = "transport";
            else activeMapCategory = "all";
            renderScheduleMarkersOnMap();
        });
    }

    private void loadPopularMapPlaces() {
        ApiClient.get(this).getPopularPlaces().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<FullApiModels.MapPlaceItem> list = response.body().places != null
                            ? response.body().places : response.body().data;
                    if (list != null) {
                        popularPlaces.clear();
                        popularPlaces.addAll(list);
                        if (stopAdapter!=null) notifyStopsChanged();
                        if (loaded) loadCover();
                        if (mapMode) renderScheduleMarkersOnMap();
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (mapMode && !isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Chưa tải được địa điểm gợi ý.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private int mapSearchVersion;

    private void runMapHybridSearch() {
        String q = binding.etMapSearch.getText() == null ? "" : binding.etMapSearch.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, "Nhập từ khóa địa điểm hoặc đối tác xanh.", Toast.LENGTH_SHORT).show();
            return;
        }
        int version = ++mapSearchVersion;
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), binding.etMapSearch)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
        ApiClient.get(this).searchMapPlaces(q).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (version != mapSearchVersion || isDestroyed() || isFinishing()) return;
                List<FullApiModels.MapPlaceItem> hits = null;
                if (response.isSuccessful() && response.body() != null) {
                    hits = response.body().places != null ? response.body().places : response.body().data;
                }
                if (hits == null) {
                    Toast.makeText(ScheduleEditorActivity.this, "Chưa tải được địa điểm. Hãy thử lại.", Toast.LENGTH_SHORT).show();
                    return;
                }
                searchPins.clear();
                for (var hit : hits) if (hit != null && hit.lat != null && hit.lng != null) searchPins.add(hit);
                if (!searchPins.isEmpty()) {
                    binding.btnClearSearchPins.setText("Xóa kết quả tìm kiếm (" + searchPins.size() + " điểm)");
                    binding.btnClearSearchPins.setVisibility(View.VISIBLE);
                    FullApiModels.MapPlaceItem first = searchPins.get(0);
                    if (first.lat != null && first.lng != null) {
                        centerScheduleMap(new GeoPoint(first.lat, first.lng));
                    }
                    renderScheduleMarkersOnMap();
                } else {
                    binding.btnClearSearchPins.setVisibility(View.GONE);
                    renderScheduleMarkersOnMap();
                    Toast.makeText(ScheduleEditorActivity.this, "Không tìm thấy địa điểm phù hợp.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) {
                if (version != mapSearchVersion || isDestroyed() || isFinishing()) return;
                Toast.makeText(ScheduleEditorActivity.this, "Lỗi tìm kiếm bản đồ.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * Web Parity Group 7: Mobile Activity Action Sheet
     * (Edit Time, Relocate on Map, Move Up/Down, Directions to Next Stop, Delete)
     */
    private boolean canEditSchedule(){ return loaded&&!paid&&!cloudReadOnly&&!cloudConflict&&pendingOwnerMutation==null&&!saving&&(localDraft||(!dirty&&accountMatches()))&&dragStop==null; }
    private void notifyStopsChanged() {
        if (stopAdapter!=null&&dragStop==null) stopAdapter.notifyDataSetChanged();
        if(dragStop==null)refreshInlineSuggestion();
    }
    private String currentDaySummary() {
        return (activeDay==0?"Tất cả các ngày":"Ngày "+activeDay)+" · "+visibleStopIndices().size()+" điểm dừng";
    }
    private void updateCompactCover(){
        if(binding==null)return;
        compactCover=binding.panelScheduleList.getScrollY()>=Math.max(sheetDp(48),binding.editorCoverCard.getBottom()-sheetDp(22));
        binding.dayHeaderSummary.setText(currentDaySummary());
        binding.tvSchedTitle.setText(compactCover&&!legOpen()?currentTitle:"Ch\u1ec9nh s\u1eeda l\u1ecbch tr\u00ecnh");
    }
    private List<Integer> visibleStopIndices() {
        List<Integer> indices = new ArrayList<>();
        for (int i=0; i<stops.size(); i++) if (activeDay == 0 || stops.get(i).dayNumber == activeDay) indices.add(i);
        return indices;
    }

    private int stopIndexAt(int position) {
        List<Integer> indices = visibleStopIndices();
        return position < 0 || position >= indices.size() ? RecyclerView.NO_POSITION : indices.get(position);
    }

    private void refreshDayPicker() {
        if (activeDay > totalDays) activeDay = Math.max(1,totalDays);
        int dayScrollX=binding.dayScroll.getScrollX();
        binding.daySelectionBar.removeAllViews();
        for (int d=0; d<=totalDays; d++) {
            final int day = d;
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText(day == 0 ? "Tất cả" : "Ngày " + day);
            chip.setCheckable(true);
            chip.setChecked(day == activeDay);
            chip.setMinHeight((int)(48 * getResources().getDisplayMetrics().density));
            var lp = new LinearLayout.LayoutParams(-2,-2);
            lp.setMarginEnd((int)(6 * getResources().getDisplayMetrics().density));
            binding.daySelectionBar.addView(chip,lp);
            chip.setOnClickListener(v -> {
                if(dragStop!=null)return;
                activeDay = day;
                refreshDayPicker();
                notifyStopsChanged();
                if (mapMode) {
                    renderScheduleMarkersOnMap();
                    focusActiveDay();
                }
            });
            if(day>0&&totalDays>1&&canEditSchedule())chip.setOnLongClickListener(v->{confirmRemoveDay(day);return true;});
        }
        if(canEditSchedule() && totalDays<30) {
            com.google.android.material.chip.Chip add=new com.google.android.material.chip.Chip(this);
            add.setText("+ Thêm ngày"); add.setMinHeight((int)(44*getResources().getDisplayMetrics().density));
            add.setOnClickListener(v -> binding.btnAddDay.performClick());
            binding.daySelectionBar.addView(add,new LinearLayout.LayoutParams(-2,-2));
        }
        String dayName=activeDay==0?"Tất cả các ngày":"Ngày "+activeDay;
        binding.dayHeaderSummary.setText(dayName+" · "+visibleStopIndices().size()+" điểm dừng");
        binding.editorActiveDay.setText(dayName+" · Điểm dừng");
        updateCompactCover();
        binding.dayScroll.post(()->{
            binding.dayScroll.scrollTo(dayScrollX,0);
            View selected=binding.daySelectionBar.getChildAt(Math.min(activeDay,binding.daySelectionBar.getChildCount()-1));
            if(selected!=null&&(selected.getLeft()<binding.dayScroll.getScrollX()
                ||selected.getRight()>binding.dayScroll.getScrollX()+binding.dayScroll.getWidth()))
                binding.dayScroll.smoothScrollTo(Math.max(0,selected.getLeft()-sheetDp(10)),0);
        });
        binding.tvStopDragHint.setVisibility(canEditSchedule()&&visibleStopIndices().size()>1?View.VISIBLE:View.GONE);
        binding.btnAddDay.setEnabled(canEditSchedule() && totalDays < 30);
        binding.btnSortDay.setEnabled(canEditSchedule() && visibleStopIndices().size() > 1);
        int dayStops=visibleStopIndices().size();
        binding.btnOptimizeDay.setVisibility(paid||cloudReadOnly?View.GONE:View.VISIBLE);
        binding.btnOptimizeDay.setEnabled(canEditSchedule()&&activeDay>0&&dayStops>=4&&dayStops<=27);
        binding.btnOptimizeDay.setText(activeDay==0?R.string.first_trip_optimize_choose_day:
                dayStops<4?R.string.first_trip_optimize_minimum:dayStops>27?R.string.first_trip_optimize_limit:R.string.first_trip_optimize);
        binding.dayEmpty.setVisibility(loaded && visibleStopIndices().isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String readNote(StopItem stop) {
        Object value = stop.metadata.get("note");
        if (value instanceof JsonElement) {
            JsonElement e = (JsonElement)value;
            return e.isJsonPrimitive() ? e.getAsString() : "";
        }
        return value == null ? "" : value.toString();
    }

    private void openEditStopCost(StopItem stop) {
        if(!canEditSchedule()||!stops.contains(stop))return;
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(Math.round(stop.cost)));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Chi phí dự kiến (₫)")
                .setView(input).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!value.matches("[0-9]{1,12}")) { input.setError("Nhập số tiền hợp lệ."); return; }
            if(!canEditSchedule()||!stops.contains(stop)){dialog.dismiss();return;}
            stop.cost = Double.parseDouble(value);
            dialog.dismiss();
            persistStopsToServer("Đã cập nhật chi phí.");
        }));
        dialog.show();
    }

    private void openEditStopNote(StopItem stop) {
        if(!canEditSchedule()||!stops.contains(stop))return;
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(3);
        input.setText(readNote(stop));
        input.setHint("Ghi chú cho chuyến đi");
        new AlertDialog.Builder(this).setTitle("Ghi chú địa điểm").setView(input)
                .setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w) -> {
                    if(!canEditSchedule()||!stops.contains(stop))return;
                    stop.metadata.put("note",input.getText().toString().trim());
                    persistStopsToServer("Đã lưu ghi chú.");
                }).show();
    }

    private void moveStopToDay(StopItem stop) {
        if(!canEditSchedule()||!stops.contains(stop))return;
        String[] days = new String[totalDays];
        for (int i=0;i<totalDays;i++) days[i] = "Ngày " + (i+1);
        new AlertDialog.Builder(this).setTitle("Chuyển sang ngày")
                .setSingleChoiceItems(days,Math.min(totalDays-1,stop.dayNumber-1),(dialog,which) -> {
                    if(!canEditSchedule()||!stops.contains(stop)){dialog.dismiss();return;}
                    stop.dayNumber = which+1; stop.day = "Ngày " + stop.dayNumber;
                    activeDay = stop.dayNumber;
                    dialog.dismiss();
                    persistStopsToServer("Đã chuyển điểm sang ngày " + stop.dayNumber);
                }).setNegativeButton("Hủy",null).show();
    }

    private String meta(StopItem stop, String... keys) {
        for(String key:keys) {
            Object value=stop.metadata.get(key);
            if(value instanceof JsonElement) { JsonElement el=(JsonElement)value; if(el.isJsonPrimitive()&&!el.getAsString().trim().isEmpty()) return el.getAsString(); }
            else if(value!=null&&!value.toString().trim().isEmpty()) return value.toString();
        }
        return "";
    }

    private String stopTypeLabel(StopItem stop) {
        return switch(meta(stop,"type","category").toLowerCase(Locale.ROOT)) {
            case "dining","food","restaurant" -> "Ẩm thực";
            case "lodging","hotel","accommodation" -> "Lưu trú";
            case "transport","rental" -> "Di chuyển";
            case "cafe","coffee" -> "Cà phê";
            default -> "Tham quan";
        };
    }

    private String stopPhoto(StopItem stop) {
        String stored=com.greensteps.mobile.util.ItineraryPhotos.stored(draftGson.toJsonTree(stop.metadata).getAsJsonObject());
        if(!stored.isEmpty())return stored;
        String serviceId=meta(stop,"serviceId","service_id","greenServiceId");
        String placeId=meta(stop,"place_id","placeId");
        if(!serviceId.isEmpty() && exactStopPhotos.containsKey("s:"+serviceId))return exactStopPhotos.get("s:"+serviceId);
        if(!placeId.isEmpty() && exactStopPhotos.containsKey("p:"+placeId))return exactStopPhotos.get("p:"+placeId);
        return com.greensteps.mobile.util.ItineraryPhotos.matchingMap(stop.title,currentDestination,stop.lat,stop.lng,
                placeId.isEmpty()?serviceId:placeId,popularPlaces);
    }
    private void loadStoredStopPhotos(){
        for(StopItem stop:stops){
            if(!stopPhoto(stop).isEmpty())continue;
            String sid=meta(stop,"serviceId","service_id","greenServiceId"),pid=meta(stop,"place_id","placeId");
            if(!sid.isEmpty()&&requestedPhotoIds.size()<20&&requestedPhotoIds.add("s:"+sid)){
                ApiClient.get(this).getServiceById(sid).enqueue(new Callback<>(){
                    @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Response<com.greensteps.mobile.data.model.CatalogItem> r){
                        if(!isDestroyed()&&r.isSuccessful()&&r.body()!=null&&sid.equals(r.body().id)){String image=com.greensteps.mobile.util.ItineraryPhotos.resolve(r.body().getDisplayImage());if(!image.isEmpty()){exactStopPhotos.put("s:"+sid,image);notifyStopsChanged();loadCover();}}
                    }
                    @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Throwable t){}
                });
            }else if(!pid.isEmpty()&&requestedPhotoIds.size()<20&&requestedPhotoIds.add("p:"+pid)){
                ApiClient.get(this).getMapPlaceDetails(pid).enqueue(new Callback<>(){
                    @Override public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> c,@NonNull Response<FullApiModels.MapPlacesResponse> r){
                        if(!isDestroyed()&&r.isSuccessful()&&r.body()!=null&&r.body().place!=null){
                            var place=r.body().place;
                            if(pid.equals(place.id)||pid.equals(place.placeId)){
                                String image=com.greensteps.mobile.util.ItineraryPhotos.mapImage(place);if(!image.isEmpty()){exactStopPhotos.put("p:"+pid,image);notifyStopsChanged();loadCover();}
                            }
                        }
                    }
                    @Override public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> c,@NonNull Throwable t){}
                });
            }
        }
    }
    private void loadSourceCover(){
        if(coverLookupStarted||!localDraft||!com.greensteps.mobile.util.ItineraryPhotos.resolve(itineraryCoverUrl).isEmpty())return;
        if(sourceTourId==null||sourceTourId.isEmpty())sourceTourId=new com.greensteps.mobile.data.local.LocalTourDraftStore(this).sourceTourFor(itineraryId);
        if(sourceTourId==null||sourceTourId.isEmpty())return;
        coverLookupStarted=true;
        ApiClient.get(this).getTourById(sourceTourId).enqueue(new Callback<>(){
            @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Response<com.greensteps.mobile.data.model.CatalogItem> r){
                if(!isDestroyed()&&r.isSuccessful()&&r.body()!=null&&sourceTourId.equals(r.body().id)){itineraryCoverUrl=r.body().getDisplayImage();loadCover();}
            }
            @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Throwable t){}
        });
    }

    private void loadCover() {
        String stored=itineraryId==null?null:getSharedPreferences("greensteps_trip_covers",MODE_PRIVATE).getString(itineraryId,null);
        String dest=java.text.Normalizer.normalize(currentDestination==null?"":currentDestination,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replace('đ','d');
        int fallback=dest.contains("da lat")?R.drawable.gs_dalat:dest.contains("hoi an")?R.drawable.gs_hoian:dest.contains("da nang")?R.drawable.gs_danang:dest.contains("phu yen")?R.drawable.gs_phuyen:R.drawable.gs_coast;
        String actual=com.greensteps.mobile.util.ItineraryPhotos.resolve(itineraryCoverUrl);
        if(actual.isEmpty()) for(StopItem stop:stops) { actual=stopPhoto(stop);if(!actual.isEmpty())break; }
        Object source=stored!=null?Uri.parse(stored):actual.isEmpty()?fallback:actual;
        com.bumptech.glide.Glide.with(this).load(source).placeholder(fallback).error(fallback).centerCrop().into(binding.editorCover);
    }

    private void shareItinerary() {
        if(!loaded)return;
        StringBuilder msg=new StringBuilder(currentTitle).append("\n").append(currentDestination).append(" · ").append(totalDays).append(" ngày");
        int previous=0;
        for(StopItem stop:stops) {
            if(stop.dayNumber!=previous){previous=stop.dayNumber; msg.append("\n\nNgày ").append(previous);}
            msg.append("\n").append(stop.time).append(" · ").append(stop.title);
        }
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,msg.toString());
        startActivity(Intent.createChooser(send,"Chia sẻ lịch trình"));
    }

    private void openInviteDialog(){
        if(!loaded||paid||!canManageTrip())return;
        if(!localDraft&&cloudRevision==null){Toast.makeText(this,"Chưa hỗ trợ cộng tác an toàn trên máy chủ này.",Toast.LENGTH_LONG).show();return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(sheetDp(18),sheetDp(8),sheetDp(18),0);
        EditText input=new EditText(this);input.setHint("Email người được mời");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);panel.addView(input);
        android.widget.RadioGroup roles=new android.widget.RadioGroup(this);
        android.widget.RadioButton viewer=new android.widget.RadioButton(this),editor=new android.widget.RadioButton(this);
        viewer.setId(View.generateViewId());viewer.setText("Chỉ xem");editor.setId(View.generateViewId());editor.setText("Cùng chỉnh sửa");
        roles.addView(viewer);roles.addView(editor);roles.check(viewer.getId());panel.addView(roles);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Tạo lời mời riêng").setView(panel)
            .setMessage("Liên kết chỉ dùng được bằng tài khoản email đã chọn. Tạo liên kết không tự gửi email.")
            .setNegativeButton("Hủy",null).setPositiveButton("Tạo liên kết",null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String email=input.getText().toString().trim();
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){input.setError("Email không hợp lệ");return;}
            String role=roles.getCheckedRadioButtonId()==editor.getId()?"editor":"viewer";
            dialog.dismiss();withCloudDraft(()->createTripInvite(email,role));
        });
    }
    private void createTripInvite(String email,String role){
        if(cloudRevision==null){Toast.makeText(this,"Chưa hỗ trợ cộng tác an toàn trên máy chủ này.",Toast.LENGTH_LONG).show();return;}
        if(itineraryId==null||!accountMatches())return;
        final String account=cloudAccount,id=itineraryId;
        ApiClient.get(this).inviteCollaborator(id,FullApiModels.InviteRequest.forRole(email,role)).enqueue(new Callback<>(){
            public void onResponse(Call<BookingModels.BasicResponse> call,Response<BookingModels.BasicResponse> response){
                if(isFinishing()||isDestroyed()||!account.equals(myId())||!id.equals(itineraryId))return;
                var body=response.body();
                if(!response.isSuccessful()||body==null||!body.success||body.inviteUrl==null||body.inviteId==null){Toast.makeText(ScheduleEditorActivity.this,"Không tạo được liên kết mời bảo mật.",Toast.LENGTH_LONG).show();return;}
                String link=body.inviteUrl;
                if(collaborationPoller!=null)collaborationPoller.inviteCreated(id);
                new AlertDialog.Builder(ScheduleEditorActivity.this).setTitle("Lời mời đã tạo — chưa gửi")
                    .setMessage(email+" · "+ScheduleCollaboration.roleLabel(role)+"\nHết hạn: "+body.expiresAt).setNegativeButton("Đóng",null)
                    .setPositiveButton("Chia sẻ liên kết",(d,w)->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,link),"Chia sẻ lời mời")))
                    .setNeutralButton("Sao chép",(d,w)->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Lời mời GreenSteps",link))).show();
            }
            public void onFailure(Call<BookingModels.BasicResponse> call,Throwable error){if(!isFinishing())Toast.makeText(ScheduleEditorActivity.this,"Mất kết nối. Chưa xác nhận được lời mời.",Toast.LENGTH_LONG).show();}
        });
    }

    private void openStopActionSheet(int position) {
        if(position<0||position>=stops.size()||dragStop!=null)return;
        StopItem stop=stops.get(position);
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        if(com.greensteps.mobile.data.model.ItineraryServiceLink.exactId(meta(stop,"service_id","serviceId","greenServiceId"))&&!paid&&canPayTrip()){labels.add("Ki\u1ec3m tra d\u1ecbch v\u1ee5 / \u0111\u01a1n \u0111\u1eb7t");actions.add(()->openPartnerService(stop,1));}
        labels.add("Xem trên bản đồ");actions.add(()->showStopOnMap(stop));
        if(position+1<stops.size()&&stops.get(position+1).dayNumber==stop.dayNumber){
            labels.add("Chỉ đường & đặt xe đến điểm tiếp theo");
            actions.add(()->{int i=stops.indexOf(stop);if(i>=0&&i+1<stops.size()&&stops.get(i+1).dayNumber==stop.dayNumber)openLegDirectionsDialog(i,i+1);});
        }
        if(canEditSchedule()){
            labels.add("Đổi tên hoạt động");actions.add(()->editStopTitle(stop));
            labels.add("Đổi vị trí trên bản đồ");actions.add(()->beginRelocate(stop));
            labels.add("Đổi giờ ("+stop.time+")");actions.add(()->openEditStopTimeDialog(stops.indexOf(stop)));
            labels.add("Sửa chi phí dự kiến");actions.add(()->openEditStopCost(stop));
            labels.add("Ghi chú");actions.add(()->openEditStopNote(stop));
            labels.add("Thêm điểm ngay sau");actions.add(()->openAddStopPicker(stop));
            if(totalDays>1){labels.add("Chuyển sang ngày khác");actions.add(()->moveStopToDay(stop));}
            if(position>0&&stops.get(position-1).dayNumber==stop.dayNumber){labels.add("Đưa lên trên");actions.add(()->moveStopOne(stop,-1));}
            if(position+1<stops.size()&&stops.get(position+1).dayNumber==stop.dayNumber){labels.add("Đưa xuống dưới");actions.add(()->moveStopOne(stop,1));}
            labels.add("Xóa khỏi lịch trình");actions.add(()->removeStopAndSave(stops.indexOf(stop)));
        }
        new AlertDialog.Builder(this).setTitle(stop.time+" · "+stop.title)
            .setItems(labels.toArray(new String[0]),(d,which)->actions.get(which).run())
            .setNegativeButton("Đóng",null).show();
    }

    private void showStopOnMap(StopItem stop){
        if(stop.lat==null||stop.lng==null){
            if(canEditSchedule())beginRelocate(stop);
            else Toast.makeText(this,"Điểm dừng chưa có tọa độ.",Toast.LENGTH_SHORT).show();
            return;
        }
        toggleMapMode(true);
        GeoPoint selected=new GeoPoint(stop.lat,stop.lng);
        googleMaps.selectMarker(selected,null);centerScheduleMap(selected);
    }

    private void openLocationOptions(StopItem stop){
        if(!stops.contains(stop))return;
        if(!canEditSchedule()){showStopOnMap(stop);return;}
        new AlertDialog.Builder(this).setTitle(stop.title)
            .setItems(new String[]{"Xem vị trí trên bản đồ","Đổi tọa độ trên bản đồ"},(d,w)->{
                if(w==0)showStopOnMap(stop);else beginRelocate(stop);
            }).setNegativeButton("Đóng",null).show();
    }

    private void editStopTitle(StopItem stop){
        if(!canEditSchedule()||!stops.contains(stop))return;
        EditText input=new EditText(this);input.setSingleLine();input.setText(stop.title);input.selectAll();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Tên hoạt động")
            .setView(input).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=input.getText().toString().trim();
            if(name.isEmpty()){input.setError("Nhập tên hoạt động");return;}
            if(!canEditSchedule()||!stops.contains(stop)){dialog.dismiss();return;}
            stop.title=name;dialog.dismiss();persistStopsToServer("Đã đổi tên hoạt động.");
        }));dialog.show();
    }

    private void moveStopOne(StopItem stop,int delta){
        if(!canEditSchedule())return;
        int from=stops.indexOf(stop),to=from+delta;
        if(from<0||to<0||to>=stops.size()||stops.get(to).dayNumber!=stop.dayNumber)return;
        Collections.swap(stops,from,to);persistStopsToServer("Đã đổi thứ tự.");
    }

    private void beginRelocate(StopItem stop){
        if(!canEditSchedule()||!stops.contains(stop))return;
        cancelMapEdit(false);
        previousMapSheetState=lastSettledSheetState;
        locatingStop=stop;locatingStopIndex=stops.indexOf(stop);
        binding.bannerLocateMode.setVisibility(View.VISIBLE);
        ((TextView)binding.bannerLocateMode.getChildAt(0)).setText("Chạm bản đồ để đổi tọa độ: "+stop.title);
        toggleMapMode(true);
        if(stop.lat!=null&&stop.lng!=null)centerScheduleMap(new GeoPoint(stop.lat,stop.lng));
        scheduleSheetPadding();
    }

    private void cancelMapEdit(boolean restoreSheet){
        boolean active=locatingStop!=null||pendingMapInsertion;
        locatingStop=null;locatingStopIndex=-1;
        pendingInsertAfter=null;pendingMapInsertion=false;
        binding.bannerLocateMode.setVisibility(View.GONE);
        if(active&&restoreSheet){
            binding.etMapSearch.clearFocus();
            androidx.core.view.WindowCompat.getInsetsController(getWindow(), binding.etMapSearch)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
            mapSearchVersion++;
            searchPins.clear();
            binding.etMapSearch.setText("");
            binding.btnClearSearchPins.setVisibility(View.GONE);
            if(scheduleSheetBehavior!=null&&isSettledSheetState(previousMapSheetState))
                scheduleSheetBehavior.setState(previousMapSheetState);
            renderScheduleMarkersOnMap();
        }
        scheduleSheetPadding();
    }

    private void openEditStopTimeDialog(int position) {
        if(!canEditSchedule()||position<0||position>=stops.size())return;
        StopItem s = stops.get(position);
        pickTime(s.time, value -> {
            if(!canEditSchedule()||!stops.contains(s))return;
            s.time = value;
            persistStopsToServer("Đã cập nhật giờ: " + value);
        });
    }

    private void pickTime(String old, java.util.function.Consumer<String> onTime) {
        int hour = 9, minute = 0;
        if (old != null && old.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) {
            hour = Integer.parseInt(old.substring(0,2));
            minute = Integer.parseInt(old.substring(3));
        }
        new android.app.TimePickerDialog(this, (picker,h,m) ->
                onTime.accept(String.format(java.util.Locale.ROOT,"%02d:%02d",h,m)), hour,minute,true).show();
    }

    /**
     * Web Parity Group 1: Google Maps Place Details BottomSheet (calls GET maps/places/details/{placeId})
     */
    private void openPlaceDetailSheet(FullApiModels.MapPlaceItem place, boolean isActivityStop) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView tvName = new TextView(this);
        tvName.setText(place.getDisplayName());
        tvName.setTextSize(17);
        tvName.setTextColor(Color.parseColor("#222222"));
        tvName.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(tvName);

        TextView tvMeta = new TextView(this);
        String ratingStr = place.rating != null ? String.format(Locale.US, "%.1f ★", place.rating) : "Chưa có đánh giá";
        tvMeta.setText(ratingStr + " • " + FormatUtils.safeText(place.hours, "Chưa rõ giờ mở cửa")
                + "\n" + FormatUtils.safeText(place.address, currentDestination));
        tvMeta.setTextSize(13);
        tvMeta.setTextColor(Color.parseColor("#6B7280"));
        tvMeta.setPadding(0, 8, 0, 14);
        root.addView(tvMeta);

        if (place.placeId != null && !place.placeId.isEmpty()) {
            ApiClient.get(this).getMapPlaceDetails(place.placeId).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                       @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                    if (response.isSuccessful() && response.body() != null && response.body().place != null) {
                        FullApiModels.MapPlaceItem det = response.body().place;
                        tvMeta.setText((det.rating != null ? det.rating + " ★" : ratingStr)
                                + " • " + FormatUtils.safeText(det.hours, "Chưa rõ giờ mở cửa")
                                + "\n" + FormatUtils.safeText(det.address, currentDestination));
                    }
                }

                @Override
                public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (!isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Không tải được thông tin địa điểm.",Toast.LENGTH_SHORT).show(); }
            });
        }

        if (!isActivityStop && canEditSchedule()) {
            MaterialButton btnAdd = new MaterialButton(this);
            btnAdd.setText("+ Thêm vào lịch trình");
            btnAdd.setOnClickListener(v -> {
                StopItem st = new StopItem();
                st.dayNumber = pendingInsertAfter!=null?pendingInsertAfter.dayNumber:activeDay == 0 ? 1 : activeDay;
                st.day = "Ngày " + st.dayNumber;
                st.time = timeAfter(pendingInsertAfter,"15:00");
                st.title = place.getDisplayName();
                st.location = FormatUtils.safeText(place.address, currentDestination);
                st.lat = place.lat;
                st.lng = place.lng;
                String photo=com.greensteps.mobile.util.ItineraryPhotos.mapImage(place);
                if(!photo.isEmpty())st.metadata.put("img",photo);
                if(place.placeId!=null)st.metadata.put("placeId",place.placeId);
                else if(place.id!=null)st.metadata.put("placeId",place.id);
                if(!canEditSchedule()){sheet.dismiss();return;}
                insertStop(st,pendingInsertAfter);
                cancelMapEdit(true);
                sheet.dismiss();
                persistStopsToServer("Đã thêm \"" + st.title + "\" vào lịch trình!");
            });
            root.addView(btnAdd);
        }

        MaterialButton btnGmaps = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnGmaps.setText("Mở trên Google Maps");
        btnGmaps.setOnClickListener(v -> {
            if (place.lat != null && place.lng != null) {
                Uri uri = Uri.parse("geo:" + place.lat + "," + place.lng + "?q=" + Uri.encode(place.getDisplayName()));
                try {startActivity(new Intent(Intent.ACTION_VIEW, uri));}
                catch(android.content.ActivityNotFoundException e){
                    Toast.makeText(this,"Thiết bị chưa có ứng dụng bản đồ.",Toast.LENGTH_SHORT).show();
                }
            }
        });
        root.addView(btnGmaps);

        MaterialButton btnShare = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnShare.setText("Chia sẻ địa điểm");
        btnShare.setOnClickListener(v -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, place.getDisplayName() + " — " + FormatUtils.safeText(place.address, currentDestination));
            startActivity(Intent.createChooser(share, "Chia sẻ địa điểm"));
        });
        root.addView(btnShare);

        sheet.setContentView(root);
        sheet.show();
    }

    /**
     * Web Parity Group 2: Leg Directions & Pre-Booking Dialog (POST maps/routes + Google Maps Navigation + Transport)
     */
    private void openLegDirectionsDialog(int fromIdx,int toIdx){
        if(fromIdx<0||toIdx!=fromIdx+1||toIdx>=stops.size()||legPanel==null)return;
        StopItem a=stops.get(fromIdx),b=stops.get(toIdx);
        if(a.dayNumber!=b.dayNumber)return;
        if(a.lat==null||a.lng==null||b.lat==null||b.lng==null){Toast.makeText(this,"H\u00e3y ghim c\u1ea3 hai \u0111i\u1ec3m tr\u00ean b\u1ea3n \u0111\u1ed3 tr\u01b0\u1edbc khi xem \u0111\u01b0\u1eddng \u0111i.",Toast.LENGTH_LONG).show();return;}
        legPanel.open(new LegDirectionsPanel.Endpoint(a.title,a.location,a.lat,a.lng,a.dayNumber+":"+a.time),new LegDirectionsPanel.Endpoint(b.title,b.location,b.lat,b.lng,b.dayNumber+":"+b.time),itineraryId,currentDestination,canPayTrip()&&canEditSchedule());
    }

    private void openAddStopPicker(StopItem anchor) {
        if(!canEditSchedule())return;
        new AlertDialog.Builder(this).setTitle(anchor==null?"Thêm điểm dừng":"Thêm sau "+anchor.title)
            .setItems(new String[]{"Tìm điểm trên bản đồ","Tự nhập hoạt động"},(d,w)->{
                if(w==0)openMapInsertion(anchor);else openAddStopSheet(anchor);
            }).setNegativeButton("Hủy",null).show();
    }

    private void openMapInsertion(StopItem anchor){
        if(!canEditSchedule())return;
        cancelMapEdit(false);
        previousMapSheetState=lastSettledSheetState;
        pendingMapInsertion=true;pendingInsertAfter=anchor;
        binding.bannerLocateMode.setVisibility(View.VISIBLE);
        ((TextView)binding.bannerLocateMode.getChildAt(0)).setText(anchor==null?"Tìm điểm để thêm vào ngày đang xem":"Tìm điểm để thêm sau "+anchor.title);
        toggleMapMode(true);
        binding.etMapSearch.requestFocus();
        binding.etMapSearch.postDelayed(()->{
            if(pendingMapInsertion&&!isDestroyed())
                ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                    .showSoftInput(binding.etMapSearch,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        },250);
    }

    private String timeAfter(StopItem anchor,String fallback){
        if(anchor==null)return fallback;
        int old=SchedulePlanningTools.minutes(anchor.time);
        return old<0?fallback:SchedulePlanningTools.clock(Math.min(1439,old+30));
    }
    private void insertStop(StopItem item,StopItem anchor) {
        int index=anchor==null?-1:stops.indexOf(anchor);
        if(index>=0&&anchor.dayNumber==item.dayNumber)stops.add(index+1,item);
        else stops.add(item);
        totalDays=Math.max(totalDays,item.dayNumber);
        activeDay=item.dayNumber;
    }
    private void openAddStopSheet() {openAddStopSheet(null);}

    private void openAddStopSheet(StopItem anchor) {openAddStopSheet(anchor,null);}
    private void openAddStopSheet(StopItem anchor,DiscoveryInsert discovery) {
        if(!canEditSchedule())return;
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        BottomSheetAddStopBinding b = BottomSheetAddStopBinding.inflate(getLayoutInflater());
        sheet.setContentView(b.getRoot());

        b.etStopDay.setText(String.valueOf(anchor!=null?anchor.dayNumber:activeDay == 0 ? 1 : activeDay));
        b.etStopTime.setFocusable(false);
        b.etStopTime.setText(timeAfter(anchor,"09:00"));
        b.etStopTime.setOnClickListener(v -> pickTime(b.etStopTime.getText().toString(), b.etStopTime::setText));
        if(discovery!=null){
            var candidate=discovery.match().candidate();
            b.etStopName.setText(candidate.title());b.etStopName.setEnabled(false);b.etStopDay.setEnabled(false);
            b.etStopTime.setText("");b.etStopCost.setText("");b.etStopCost.setHint("D\u1ef1 to\u00e1n c\u1ee7a b\u1ea1n");
            TextView explain=new TextView(this);explain.setTextColor(getColor(R.color.gs_text_secondary));explain.setTextSize(13);
            explain.setText("Ch\u1ecdn gi\u1edd n\u1eb1m gi\u1eefa "+anchor.time+" v\u00e0 "+discovery.next().time+". \u01af\u1edbc t\u00ednh kh\u00f4ng x\u00e1c nh\u1eadn \u0111\u1ee7 th\u1eddi gian gh\u00e9 th\u0103m. Nh\u1eadp d\u1ef1 to\u00e1n th\u1ef1c t\u1ebf; ch\u1ec9 nh\u1eadp 0 khi b\u1ea1n bi\u1ebft mi\u1ec5n ph\u00ed. Kh\u00f4ng \u0111\u1eb7t ch\u1ed7 t\u1ef1 \u0111\u1ed9ng.");
            ((LinearLayout)b.getRoot()).addView(explain,2);
        }
        b.btnSaveNewStop.setOnClickListener(v -> {
            String name = b.etStopName.getText() == null ? "" : b.etStopName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập tên điểm dừng.", Toast.LENGTH_SHORT).show();
                return;
            }
            String dayText = b.etStopDay.getText().toString().trim();
            if (!dayText.matches("[1-9][0-9]{0,2}")) { b.etStopDay.setError("Nhập ngày hợp lệ."); return; }
            int dayNum = Integer.parseInt(dayText);
            if (dayNum > 30) { b.etStopDay.setError("Tối đa 30 ngày."); return; }
            String time = b.etStopTime.getText() == null ? "09:00" : b.etStopTime.getText().toString().trim();
            String amount = b.etStopCost.getText().toString().trim();
            if (!amount.isEmpty() && !amount.matches("[0-9]{1,12}")) {
                b.etStopCost.setError("Nhập chi phí bằng đồng, không có dấu phân cách.");
                return;
            }
            if(discovery!=null){
                if(amount.isEmpty()){b.etStopCost.setError("Nh\u1eadp d\u1ef1 to\u00e1n; kh\u00f4ng m\u1eb7c \u0111\u1ecbnh 0.");return;}
                int chosen=ScheduleHealthLogic.clock(time),start=ScheduleHealthLogic.clock(anchor.time),end=ScheduleHealthLogic.clock(discovery.next().time);
                if(!discovery.fresh().getAsBoolean()||!stops.contains(anchor)||!stops.contains(discovery.next())||healthProtected(anchor)||healthProtected(discovery.next())||dayNum!=anchor.dayNumber){
                    sheet.dismiss();staleHealth();return;
                }
                if(chosen<=start||chosen>=end||chosen<start+routeDwell(anchor)){
                    b.etStopTime.setError("Ch\u1ecdn gi\u1edd sau \u0111i\u1ec3m tr\u01b0\u1edbc v\u00e0 tr\u01b0\u1edbc \u0111i\u1ec3m sau.");return;
                }
            }
            double cost = amount.isEmpty() ? 0 : Double.parseDouble(amount);

            StopItem item = new StopItem();
            item.dayNumber = dayNum;
            item.day = "Ngày " + dayNum;
            item.time = time.isEmpty() ? "09:00" : time;
            item.title = name;
            item.location = currentDestination;
            item.cost = cost;
            if(discovery!=null){
                var c=discovery.match().candidate();item.lat=c.lat();item.lng=c.lng();item.location=FormatUtils.safeText(c.address(),currentDestination);
                var p=c.value();
                if(p.catalog()!=null){
                    var service=p.catalog();item.metadata.put("serviceId",service.id);if(service.type!=null)item.metadata.put("type",service.type);if(service.isPartner!=null)item.metadata.put("is_partner",service.isPartner);
                    if(!service.getDisplayImage().isEmpty())item.metadata.put("img",service.getDisplayImage());
                }else if(p.map()!=null){
                    var place=p.map();if(c.placeId()!=null)item.metadata.put("placeId",c.placeId());
                    String photo=com.greensteps.mobile.util.ItineraryPhotos.mapImage(place);if(!photo.isEmpty())item.metadata.put("img",photo);
                }
            }
            if(!canEditSchedule()){sheet.dismiss();return;}
            insertStop(item,anchor);

            sheet.dismiss();
            persistStopsToServer("Đã thêm điểm dừng vào lịch trình!");
        });

        sheet.show();
    }

    private boolean handleStopDragTouch(StopItem stop,View handle,android.view.MotionEvent event){
        switch(event.getActionMasked()){
            case android.view.MotionEvent.ACTION_DOWN:
                if(!canEditSchedule()||!stops.contains(stop))return false;
                dragGestureCancelled=false;
                dragStop=stop;dragOriginal=new ArrayList<>(stops);dragStartX=event.getRawX();dragStartY=dragY=event.getRawY();
                pressedDragHandle=handle;dragMoved=false;lastDragSwap=0;
                handle.getParent().requestDisallowInterceptTouchEvent(true);
                scheduleSheetBehavior.setDraggable(false);
                return true;
            case android.view.MotionEvent.ACTION_MOVE:
                if(dragGestureCancelled)return true;
                if(dragStop!=stop)return false;
                if(event.getPointerCount()!=1){dragGestureCancelled=true;finishStopDrag(false);return true;}
                dragY=event.getRawY();
                StopDragGesture.Intent intent=StopDragGesture.classify(event.getRawX()-dragStartX,dragY-dragStartY,android.view.ViewConfiguration.get(this).getScaledTouchSlop());
                if(!dragMoved&&intent==StopDragGesture.Intent.CANCEL){dragGestureCancelled=true;finishStopDrag(false);return true;}
                if(!dragMoved&&intent==StopDragGesture.Intent.VERTICAL){
                    dragMoved=true;handle.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    View row=(View)handle.getParent().getParent();
                    row.setAlpha(.82f);row.setElevation(sheetDp(6));
                    binding.panelScheduleList.postOnAnimation(dragAutoScroll);
                }
                if(dragMoved)moveDraggedStop();
                return true;
            case android.view.MotionEvent.ACTION_UP:
                if(dragGestureCancelled){dragGestureCancelled=false;return true;}
                if(dragStop!=stop)return false;
                boolean tapped=!dragMoved&&StopDragGesture.classify(event.getRawX()-dragStartX,event.getRawY()-dragStartY,android.view.ViewConfiguration.get(this).getScaledTouchSlop())==StopDragGesture.Intent.PENDING;
                finishStopDrag(dragMoved);
                if(tapped)handle.performClick();
                return true;
            case android.view.MotionEvent.ACTION_POINTER_DOWN:
                dragGestureCancelled=true;
                if(dragStop!=null)finishStopDrag(false);
                return true;
            case android.view.MotionEvent.ACTION_CANCEL:
                if(dragStop!=null)finishStopDrag(false);
                dragGestureCancelled=false;return true;
            default: return dragGestureCancelled||dragStop!=null;
        }
    }

    private void moveDraggedStop(){
        if(dragStop==null||!dragMoved)return;
        long now=android.os.SystemClock.uptimeMillis();
        if(now-lastDragSwap<72)return;
        int from=stops.indexOf(dragStop);
        if(from<0)return;
        List<Integer> visible=visibleStopIndices();
        int fromAdapter=visible.indexOf(from);
        if(fromAdapter<0)return;
        int[] pos=new int[2];
        // Pick the neighbour whose center was crossed, not the whole card.
        // A drag can reverse freely even after moving past its initial position.
        for(int candidate:new int[]{fromAdapter-1,fromAdapter+1}){
            if(candidate<0||candidate>=visible.size())continue;
            int to=visible.get(candidate);
            if(stops.get(to).dayNumber!=dragStop.dayNumber)continue;
            RecyclerView.ViewHolder target=binding.rvScheduleStops.findViewHolderForAdapterPosition(candidate);
            if(target==null)continue;
            target.itemView.getLocationOnScreen(pos);
            float center=pos[1]+target.itemView.getHeight()/2f;
            if((candidate<fromAdapter&&dragY<center)||(candidate>fromAdapter&&dragY>center)){
                stops.add(to,stops.remove(from));
                stopAdapter.notifyItemMoved(fromAdapter,candidate);
                lastDragSwap=now;return;
            }
        }
    }

    private void finishStopDrag(boolean commit){
        if(dragStop==null)return;
        binding.panelScheduleList.removeCallbacks(dragAutoScroll);
        boolean changed=dragOriginal!=null&&!dragOriginal.equals(stops);
        if(!commit&&changed){stops.clear();stops.addAll(dragOriginal);}
        if(pressedDragHandle!=null&&pressedDragHandle.getParent()!=null){
            if(pressedDragHandle.getParent().getParent() instanceof View){
                View row=(View)pressedDragHandle.getParent().getParent();
                row.setAlpha(1f);row.setElevation(0);
            }
            pressedDragHandle.getParent().requestDisallowInterceptTouchEvent(false);
        }
        pressedDragHandle=null;dragStop=null;dragOriginal=null;dragMoved=false;
        scheduleSheetBehavior.setDraggable(true);
        if(changed&&commit)persistStopsToServer("Đã lưu thứ tự điểm dừng.");
        else notifyStopsChanged();
    }

    private void showUndo(String message,Runnable restore) {
        if(undoBar!=null)undoBar.dismiss();
        undoBar=com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),message,
            8000).setAnchorView(binding.bottomCheckoutBar)
            .setAction("Hoàn tác",v->{undoBar=null;restore.run();});
        undoBar.show();
    }

    private void confirmRemoveDay(int day) {
        if(!canEditSchedule()||totalDays<=1||day<1||day>totalDays)return;
        int count=0;for(StopItem stop:stops)if(stop.dayNumber==day)count++;
        new AlertDialog.Builder(this).setTitle("Xóa ngày "+day+"?")
            .setMessage("Gồm "+count+" điểm dừng. Các ngày sau sẽ được đánh số lại.")
            .setNegativeButton("Hủy",null).setPositiveButton("Xóa ngày",(d,w)->{
                if(!canEditSchedule())return;
                int oldDays=totalDays,oldActive=activeDay;
                ArrayList<StopItem> old=new ArrayList<>(stops);
                HashMap<StopItem,Integer> oldDay=new HashMap<>();
                for(StopItem stop:old)oldDay.put(stop,stop.dayNumber);
                stops.removeIf(stop->stop.dayNumber==day);
                for(StopItem stop:stops)if(stop.dayNumber>day){stop.dayNumber--;stop.day="Ngày "+stop.dayNumber;}
                totalDays--;activeDay=Math.max(1,Math.min(day,totalDays));
                persistStopsToServer("Đã xóa ngày.");
                showUndo("Đã xóa ngày "+day,()->{
                    if(!canEditSchedule())return;
                    stops.clear();stops.addAll(old);
                    for(StopItem stop:stops){stop.dayNumber=oldDay.get(stop);stop.day="Ngày "+stop.dayNumber;}
                    totalDays=oldDays;activeDay=oldActive;persistStopsToServer("Đã hoàn tác xóa ngày.");
                });
            }).show();
    }

    private void removeStopAndSave(int position) {
        if(!canEditSchedule()||position<0||position>=stops.size())return;
        StopItem chosen=stops.get(position);
        new AlertDialog.Builder(this).setTitle("Xóa điểm dừng?").setMessage(chosen.title)
            .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(dialog,w)->{
                if(!canEditSchedule())return;
                int at=stops.indexOf(chosen);if(at<0)return;
                stops.remove(at);
                persistStopsToServer("Đã xóa điểm dừng.");
                showUndo("Đã xóa điểm dừng",()->{
                    if(!canEditSchedule()||stops.contains(chosen))return;
                    stops.add(Math.min(at,stops.size()),chosen);
                    activeDay=chosen.dayNumber;
                    persistStopsToServer("Đã hoàn tác xóa điểm.");
                });
            }).show();
    }

    private record RouteDraft(int day,String fingerprint,List<StopItem> original,String[] times,int[] slots,int[] dwell,double[][] points,boolean[] hard,boolean[] eligible){}
    private Runnable pendingRouteUndo;
    private boolean metadataSet(StopItem stop,String... keys){
        for(String key:keys){Object raw=stop.metadata.get(key);if(raw instanceof JsonElement&&(((JsonElement)raw).isJsonObject()||((JsonElement)raw).isJsonArray()))return true; if(raw instanceof java.util.Map||raw instanceof java.util.Collection)return true;String value=meta(stop,key);if(!com.greensteps.mobile.util.CompatText.isBlank(value)&&!"false".equalsIgnoreCase(value)&&!"null".equalsIgnoreCase(value)&&!"0".equals(value))return true;}return false;
    }
    private boolean protectedRouteStop(StopItem stop){
        String type=meta(stop,"type").toLowerCase(Locale.ROOT);
        // Never move catalog services, lodging, transportation, appointments, reserved stops or their direct approaches.
        return com.greensteps.mobile.data.model.ItineraryServiceLink.exactId(meta(stop,"service_id","serviceId","greenServiceId"))||
            java.util.Arrays.asList("lodging","hotel","transport","flight","train","bus","ticket","reservation","booking").contains(type)||
            metadataSet(stop,"is_partner","isPartner","bookingId","booking_id","reservationId","reservation_id","orderId","order_id","bookingStatus","booking_status","booking","reservation",
                "fixedTime","fixed_time","isFixed","locked","timeLocked","time_locked","appointment","appointmentTime","appointment_time","reservationTime","reservation_time","startAt","endAt","timeWindow","time_window","time_window_start","time_window_end","fixedStart","fixedEnd","earliestTime","latestTime","checkIn","checkOut");
    }
    private int routeDwell(StopItem stop){
        String value=meta(stop,"durationMinutes","durationMin","duration_minutes","duration_min","dwellMinutes","dwell_minutes","stayMinutes","stay_minutes");
        if(!com.greensteps.mobile.util.CompatText.isBlank(value))try{double minutes=Double.parseDouble(value);if(Double.isFinite(minutes)&&minutes>0)return (int)Math.min(1440,Math.ceil(minutes));}catch(Exception ignored){}
        return 0;
    }
    private void optimizeDayRoute(){
        if(!canEditSchedule()||dirty){Toast.makeText(this,"Lưu lịch trình trước khi tối ưu.",Toast.LENGTH_SHORT).show();return;}
        if(activeDay==0){Toast.makeText(this,"Chọn một ngày cụ thể trước.",Toast.LENGTH_SHORT).show();return;}
        List<Integer> indices=visibleStopIndices();int n=indices.size();
        if(n<4||n>27){Toast.makeText(this,"Cần 4–27 điểm dừng trong ngày.",Toast.LENGTH_LONG).show();return;}
        List<StopItem> original=new ArrayList<>();double[][] points=new double[n][2];String[] times=new String[n];int[] slots=new int[n],dwell=new int[n];boolean[] hard=new boolean[n],all=new boolean[n];Arrays.fill(all,true);
        for(int i=0;i<n;i++){
            StopItem stop=stops.get(indices.get(i));int time=SchedulePlanningTools.minutes(stop.time);
            if(!DayRouteOptimizer.valid(stop.lat,stop.lng)){Toast.makeText(this,"Điểm “"+stop.title+"” chưa có tọa độ hợp lệ. Ghim vị trí trước khi tối ưu.",Toast.LENGTH_LONG).show();return;}
            if(time<0||i>0&&slots[i-1]>=time){Toast.makeText(this,"Giờ của “"+stop.title+"” chưa hợp lệ hoặc chưa tăng dần. Sửa lịch trước.",Toast.LENGTH_LONG).show();return;}
            original.add(stop);times[i]=stop.time;slots[i]=time;dwell[i]=routeDwell(stop);hard[i]=protectedRouteStop(stop);points[i][0]=stop.lat;points[i][1]=stop.lng;
        }
        boolean[] eligible=DayRouteOptimizer.protect(all,hard);
        if(!DayRouteOptimizer.hasRun(eligible)){new AlertDialog.Builder(this).setTitle("Không đủ điểm linh hoạt")
            .setMessage("Điểm đầu/cuối, điểm có lịch hẹn, dịch vụ đặt trước hoặc liên kết đối tác và các điểm liền kề được giữ nguyên. Cần ít nhất hai điểm linh hoạt liên tiếp để đổi thứ tự an toàn.").setPositiveButton("Đóng",null).show();return;}
        RouteDraft draft=new RouteDraft(activeDay,aiSnapshot().fingerprint(),original,times,slots,dwell,points,hard,eligible);
        new AlertDialog.Builder(this).setTitle("Tối ưu tuyến ngày "+activeDay).setItems(new String[]{"Ưu tiên quãng đường ngắn","Ưu tiên thời gian di chuyển"},(d,i)->{
            if(!sameRouteDraft(draft.day(),draft.fingerprint()))return;
            DayRouteOptimizer.Objective objective=i==0?DayRouteOptimizer.Objective.DISTANCE:DayRouteOptimizer.Objective.TIME;
            new AlertDialog.Builder(this).setTitle("Phương tiện di chuyển").setItems(new String[]{"Ô tô","Xe máy","Đi bộ"},(m,k)->chooseRouteStops(draft,objective,DayRouteOptimizer.Mode.values()[k])).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Hủy",null).show();
    }
    private boolean sameRouteDraft(int day,String fingerprint){
        return !isFinishing()&&!isDestroyed()&&canEditSchedule()&&(!localDraft||!dirty)&&activeDay==day&&fingerprint.equals(aiSnapshot().fingerprint());
    }
    private void chooseRouteStops(RouteDraft draft,DayRouteOptimizer.Objective objective,DayRouteOptimizer.Mode mode){
        if(!sameRouteDraft(draft.day(),draft.fingerprint()))return;
        List<Integer> selectable=new ArrayList<>();List<String> labels=new ArrayList<>();boolean[] selected=new boolean[draft.original().size()];
        for(int i=1;i<selected.length-1;i++)if(draft.eligible()[i]){selectable.add(i);labels.add(draft.times()[i]+"  "+draft.original().get(i).title);}
        new AlertDialog.Builder(this).setTitle("Chọn điểm linh hoạt (không có giờ hẹn)")
            .setMultiChoiceItems(labels.toArray(new String[0]),new boolean[labels.size()],(d,i,checked)->selected[selectable.get(i)]=checked)
            .setNegativeButton("Hủy",null).setPositiveButton("Tìm tuyến tốt hơn",(d,w)->{
                if(!sameRouteDraft(draft.day(),draft.fingerprint()))return;
                if(!DayRouteOptimizer.hasRun(selected)){Toast.makeText(this,"Chọn ít nhất hai điểm linh hoạt liên tiếp; điểm không chọn vẫn cố định.",Toast.LENGTH_LONG).show();return;}
                List<List<Integer>> alternatives=DayRouteOptimizer.alternatives(draft.points(),selected);
                if(alternatives.isEmpty()){Toast.makeText(this,"Chưa tìm thấy thứ tự tốt hơn trong các đoạn được chọn.",Toast.LENGTH_LONG).show();return;}
                alternatives.removeIf(order->!DayRouteOptimizer.fitsChangedSlots(draft.points(),order,draft.slots(),draft.dwell(),mode));
                if(alternatives.isEmpty()){Toast.makeText(this,"Các tuyến đề xuất không đủ thời gian giữa các điểm. Giữ lịch hiện tại.",Toast.LENGTH_LONG).show();return;}
                compareRouteCandidates(draft,objective,mode,alternatives);
            }).show();
    }
    private Call<FullApiModels.RouteResponse> roadComparison(double[][] points,List<Integer> order,DayRouteOptimizer.Mode mode){
        List<FullApiModels.LatLngPoint> positions=new ArrayList<>();
        for(int i:order)positions.add(new FullApiModels.LatLngPoint(points[i][0],points[i][1]));
        return ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(positions.get(0),positions.get(positions.size()-1),positions.subList(1,positions.size()-1),mode.api));
    }
    private DayRouteOptimizer.Metrics routeMetrics(FullApiModels.RouteResponse body,DayRouteOptimizer.Mode mode){
        if(body==null||!body.success||body.travelMode!=null&&!mode.api.equals(body.travelMode))return null;
        var metrics=new DayRouteOptimizer.Metrics(body.kilometers(),body.minutes());return metrics.valid()&&metrics.km()>0&&metrics.minutes()>0?metrics:null;
    }
    private boolean routeDayBudget(RouteDraft draft,DayRouteOptimizer.Metrics metrics){
        int budget=draft.slots()[draft.slots().length-1]-draft.slots()[0];for(int i=0;i<draft.dwell().length-1;i++)budget-=draft.dwell()[i];
        return budget>=Math.ceil(metrics.minutes());
    }
    private void compareRouteCandidates(RouteDraft draft,DayRouteOptimizer.Objective objective,DayRouteOptimizer.Mode mode,List<List<Integer>> alternatives){
        List<List<Integer>> orders=new ArrayList<>();orders.add(DayRouteOptimizer.identity(draft.original().size()));orders.addAll(alternatives);
        // At most 3 route requests (current + 2 candidate orders). No expensive N×N network matrix.
        List<Call<FullApiModels.RouteResponse>> calls=new ArrayList<>();for(var order:orders)calls.add(roadComparison(draft.points(),order,mode));
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle("Đang so sánh tuyến")
            .setMessage("Lấy quãng đường và thời gian di chuyển từ Google Maps. Lịch chưa thay đổi.")
            .setNegativeButton("Hủy",(d,w)->calls.forEach(Call::cancel)).create();
        waiting.setOnCancelListener(d->calls.forEach(Call::cancel));waiting.show();
        DayRouteOptimizer.Metrics[] metrics=new DayRouteOptimizer.Metrics[calls.size()];java.util.concurrent.atomic.AtomicInteger remaining=new java.util.concurrent.atomic.AtomicInteger(calls.size());
        for(int i=0;i<calls.size();i++){
            final int slot=i;calls.get(i).enqueue(new Callback<FullApiModels.RouteResponse>(){
                private void done(FullApiModels.RouteResponse value){
                    metrics[slot]=routeMetrics(value,mode);
                    if(remaining.decrementAndGet()!=0||isDestroyed()||isFinishing()||!waiting.isShowing())return;
                    waiting.dismiss();if(!sameRouteDraft(draft.day(),draft.fingerprint()))return;
                    int best=-1;boolean anyComparable=false;
                    if(metrics[0]!=null)for(int j=1;j<metrics.length;j++)if(metrics[j]!=null){
                        anyComparable=true;
                        if(DayRouteOptimizer.improved(metrics[0],metrics[j],objective)&&routeDayBudget(draft,metrics[j])&&(best<0||DayRouteOptimizer.score(metrics[j],objective)<DayRouteOptimizer.score(metrics[best],objective)))best=j;
                    }
                    if(best>=0){showRoutePreview(draft,objective,mode,orders.get(best),metrics[0],metrics[best],true);return;}
                    if(anyComparable){Toast.makeText(ScheduleEditorActivity.this,"Tuyến gợi ý không tốt hơn theo mục tiêu hoặc không đủ thời gian. Giữ lịch cũ.",Toast.LENGTH_LONG).show();return;}
                    // No comparable Google result: clearly labeled offline straight-line estimate, never pretend road data.
                    DayRouteOptimizer.Metrics baseline=DayRouteOptimizer.estimate(draft.points(),orders.get(0),mode),candidate=null;
                    for(int j=1;j<orders.size();j++){
                        DayRouteOptimizer.Metrics estimate=DayRouteOptimizer.estimate(draft.points(),orders.get(j),mode);
                        if(DayRouteOptimizer.improved(baseline,estimate,objective)&&routeDayBudget(draft,estimate)&&(candidate==null||DayRouteOptimizer.score(estimate,objective)<DayRouteOptimizer.score(candidate,objective))){best=j;candidate=estimate;}
                    }
                    if(best<0){Toast.makeText(ScheduleEditorActivity.this,"Không đủ dữ liệu hoặc không có tuyến ước tính tốt hơn.",Toast.LENGTH_LONG).show();return;}
                    showRoutePreview(draft,objective,mode,orders.get(best),baseline,candidate,false);
                }
                @Override public void onResponse(@NonNull Call<FullApiModels.RouteResponse> c,@NonNull Response<FullApiModels.RouteResponse> r){done(r.isSuccessful()?r.body():null);}
                @Override public void onFailure(@NonNull Call<FullApiModels.RouteResponse> c,@NonNull Throwable t){done(null);}
            });
        }
    }
    private void showRoutePreview(RouteDraft draft,DayRouteOptimizer.Objective objective,DayRouteOptimizer.Mode mode,List<Integer> order,DayRouteOptimizer.Metrics before,DayRouteOptimizer.Metrics after,boolean road){
        boolean hard=false,unknownDwell=false;for(boolean b:draft.hard())hard|=b;for(int dwell:draft.dwell())unknownDwell|=dwell==0;
        boolean mayApply=road||!hard;
        String modeLabel=mode==DayRouteOptimizer.Mode.DRIVE?"Ô tô":mode==DayRouteOptimizer.Mode.MOTORBIKE?"Xe máy":"Đi bộ";
        StringBuilder msg=new StringBuilder("Ưu tiên "+(objective==DayRouteOptimizer.Objective.TIME?"thời gian":"quãng đường")+" • "+modeLabel+"\n"+(road?"Nguồn: Google Maps (tổng tuyến).":"Ước tính đường chim bay; thời gian = khoảng cách × 1,25 / "+(int)mode.speed+" km/h. Không phải tuyến đường thật.")+"\n\nHiện tại: "+RouteMetrics.describe(before.km(),before.minutes())+"\nĐề xuất: "+RouteMetrics.describe(after.km(),after.minutes())+"\n\nGiữ nguyên ngày, giờ của điểm cố định/đã đặt và hai điểm đầu/cuối. Khoảng cách giữa chặng được kiểm tra theo ước tính, không đảm bảo giao thông hay giờ mở cửa."+(unknownDwell?" Một số điểm chưa có thời lượng tham quan.":"")+(mayApply?"":"\nCó điểm được bảo vệ; chỉ xem tham khảo khi chưa xác minh được tuyến thật.")+"\n\nTrước → Sau\n");
        for(int j=0;j<order.size();j++)msg.append(draft.times()[j]).append("  ").append(draft.original().get(j).title).append(order.get(j)==j?" (giữ nguyên)":"\n      → "+draft.original().get(order.get(j)).title).append('\n');
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Xem trước tuyến ngày "+draft.day()).setMessage(msg.toString()).setNegativeButton("Giữ lịch cũ",null);
        if(mayApply)dialog.setPositiveButton(road?"Áp dụng đề xuất":"Chấp nhận ước tính",(d,w)->applyRouteChoice(draft,order));
        dialog.show();
    }
    private void applyRouteChoice(RouteDraft draft,List<Integer> order){
        if(!sameRouteDraft(draft.day(),draft.fingerprint())){Toast.makeText(this,"Lịch trình đã thay đổi. Hãy tối ưu lại.",Toast.LENGTH_LONG).show();return;}
        List<Integer> indices=visibleStopIndices();if(indices.size()!=order.size())return;
        for(int j=0;j<order.size();j++){StopItem stop=draft.original().get(order.get(j));stop.time=draft.times()[j];stops.set(indices.get(j),stop);}
        String applied=aiSnapshot().fingerprint();
        pendingRouteUndo=()->{
            if(!sameRouteDraft(draft.day(),applied))return;
            showUndo("Đã lưu tuyến đề xuất",()->{
                if(!sameRouteDraft(draft.day(),applied)){Toast.makeText(this,"Lịch đã thay đổi hoặc đang đồng bộ; không ghi đè lịch mới.",Toast.LENGTH_LONG).show();return;}
                List<Integer> current=visibleStopIndices();if(current.size()!=draft.original().size())return;
                for(int j=0;j<current.size();j++){StopItem original=draft.original().get(j);original.time=draft.times()[j];stops.set(current.get(j),original);}
                persistStopsToServer("Đã khôi phục tuyến cũ.");
            });
        };
        persistStopsToServer("Đã áp dụng tuyến đề xuất.");
    }
    private void deliverRouteUndo(){Runnable undo=pendingRouteUndo;pendingRouteUndo=null;if(undo!=null)undo.run();}
    private LinearLayout inlineHintView;
    private TextView inlineHintText;
    private MaterialButton inlineHintOpen;
    private final Set<String> dismissedInlineHints=new java.util.LinkedHashSet<>();
    private ScheduleInlineHintLogic.Hint inlineHint;
    private void installInlineSuggestion(){
        if(!(binding.rvScheduleStops.getParent() instanceof LinearLayout parent))return;
        inlineHintView=new LinearLayout(this);inlineHintView.setTag("schedule_inline_hint");inlineHintView.setOrientation(LinearLayout.VERTICAL);
        inlineHintView.setBackgroundResource(R.drawable.bg_surface_hairline);inlineHintView.setPadding(sheetDp(10),sheetDp(6),sheetDp(10),sheetDp(4));
        inlineHintText=new TextView(this);inlineHintText.setTextColor(getColor(R.color.gs_text_primary));inlineHintText.setTextSize(13);inlineHintView.addView(inlineHintText);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);actions.setGravity(android.view.Gravity.CENTER_VERTICAL);
        inlineHintOpen=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);inlineHintOpen.setAllCaps(false);inlineHintOpen.setMinHeight(sheetDp(48));inlineHintOpen.setTag("schedule_inline_open");actions.addView(inlineHintOpen,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton skip=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);skip.setText("B\u1ecf qua");skip.setStrokeWidth(0);skip.setPadding(sheetDp(8),0,sheetDp(8),0);skip.setAllCaps(false);skip.setMinHeight(sheetDp(48));skip.setTag("schedule_inline_dismiss");actions.addView(skip,new LinearLayout.LayoutParams(-2,-2));inlineHintView.addView(actions);
        inlineHintOpen.setOnClickListener(v->{
            if(inlineHint==null||dragStop!=null)return;ScheduleInlineHintLogic.Hint selected=inlineHint;
            refreshInlineSuggestion();if(inlineHint==null||!selected.key().equals(inlineHint.key()))return;
            if(selected.kind()==ScheduleInlineHintLogic.Kind.GAP)showRouteDiscovery();else showTimeConflicts();
        });
        skip.setOnClickListener(v->{if(inlineHint!=null){dismissedInlineHints.add(inlineHint.key());while(dismissedInlineHints.size()>32)dismissedInlineHints.remove(dismissedInlineHints.iterator().next());refreshInlineSuggestion();}});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=sheetDp(6);
        parent.addView(inlineHintView,parent.indexOfChild(binding.rvScheduleStops),lp);inlineHintView.setVisibility(View.GONE);
    }
    private void refreshInlineSuggestion(){
        if(inlineHintView==null||dragStop!=null)return;
        ScheduleInlineHintLogic.Hint found=loaded&&healthAccess()?ScheduleInlineHintLogic.choose(healthRows(),activeDay,canEditSchedule()&&!dirty):null;
        if(found==null||dismissedInlineHints.contains(found.key())){inlineHint=null;inlineHintView.setVisibility(View.GONE);return;}
        inlineHint=found;
        if(found.kind()==ScheduleInlineHintLogic.Kind.CHECK_HOURS){
            inlineHintText.setText("C\u1ea7n ki\u1ec3m tra gi\u1edd: "+found.first()+" · "+found.second());
            inlineHintOpen.setText("Ki\u1ec3m tra gi\u1edd");
        }else{
            inlineHintText.setText("C\u00f2n kho\u1ea3ng "+found.minutes()+" ph\u00fat gi\u1eefa hai \u0111i\u1ec3m (ch\u01b0a t\u00ednh di chuy\u1ec3n).");
            inlineHintOpen.setText("G\u1ee3i \u00fd d\u1ecdc tuy\u1ebfn");
        }
        inlineHintView.setVisibility(View.VISIBLE);
    }

    private record DiscoveryInsert(RouteDiscoveryLogic.Match<RouteDiscoveryDialog.Place> match,StopItem next,java.util.function.BooleanSupplier fresh) {}
    private void showRouteDiscovery(){
        if(!loaded||!healthAccess())return;
        if(activeDay<=0){Toast.makeText(this,"Ch\u1ecdn m\u1ed9t ng\u00e0y c\u1ee5 th\u1ec3 tr\u01b0\u1edbc khi t\u00ecm g\u1ee3i \u00fd.",Toast.LENGTH_LONG).show();return;}
        if(pendingMapInsertion||locatingStop!=null||dragStop!=null||legOpen()){Toast.makeText(this,"Ho\u00e0n t\u1ea5t thao t\u00e1c tr\u00ean b\u1ea3n \u0111\u1ed3 ho\u1eb7c l\u1ecbch tr\u01b0\u1edbc.",Toast.LENGTH_SHORT).show();return;}
        final int day=activeDay;final String scope=healthScope(),fingerprint=aiSnapshot().fingerprint();
        List<StopItem> original=new ArrayList<>();List<RouteDiscoveryLogic.Anchor> anchors=new ArrayList<>();
        for(StopItem s:stops)if(s.dayNumber==day){
            original.add(s);anchors.add(new RouteDiscoveryLogic.Anchor(healthId(s),meta(s,"placeId","place_id"),meta(s,"serviceId","service_id","greenServiceId"),s.title,s.lat,s.lng,s.time,healthProtected(s)));
        }
        if(!RouteDiscoveryLogic.validRoute(anchors)){
            new AlertDialog.Builder(this).setTitle("Ch\u01b0a \u0111\u1ee7 d\u1eef li\u1ec7u tuy\u1ebfn").setMessage("C\u1ea7n \u00edt nh\u1ea5t hai \u0111i\u1ec3m v\u00e0 t\u1ecda \u0111\u1ed9 h\u1ee3p l\u1ec7 cho t\u1ea5t c\u1ea3 \u0111i\u1ec3m c\u1ee7a ng\u00e0y \u0111ang xem (t\u1ed1i \u0111a 100 \u0111i\u1ec3m). Kh\u00f4ng n\u1ed1i t\u1eaft qua \u0111i\u1ec3m thi\u1ebfu v\u1ecb tr\u00ed.").setPositiveButton("\u0110\u00f3ng",null).show();return;
        }
        List<FullApiModels.MapPlaceItem> places=new ArrayList<>(searchPins);places.addAll(popularPlaces);
        java.util.function.BooleanSupplier fresh=()->!isDestroyed()&&!isFinishing()&&loaded&&healthAccess()&&day==activeDay&&scope.equals(healthScope())&&fingerprint.equals(aiSnapshot().fingerprint());
        java.util.function.BooleanSupplier editable=()->fresh.getAsBoolean()&&canEditSchedule()&&!dirty&&!pendingMapInsertion&&locatingStop==null&&!legOpen();
        new RouteDiscoveryDialog(this,day,anchors,places,fresh,editable,match->{
            int n=match.afterIndex();
            if(!editable.getAsBoolean()||n<0||n+1>=original.size()||match.protectedLeg()||!match.orderedTimes()||healthProtected(original.get(n))||healthProtected(original.get(n+1)))return;
            openAddStopSheet(original.get(n),new DiscoveryInsert(match,original.get(n+1),editable));
        }).show();
    }

    private void installPlanningTools(){
        LinearLayout row=(LinearLayout)binding.btnSortDay.getParent();
        MaterialButton more=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        more.setText("Công cụ  ⋮");more.setAllCaps(false);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMarginStart((int)(8*getResources().getDisplayMetrics().density));row.addView(more,params);
        more.setOnClickListener(v->{
            if(!loaded)return;
            android.widget.PopupMenu menu=new android.widget.PopupMenu(this,more);
            menu.getMenu().add("Ngày đi/về");menu.getMenu().add("Sổ tay & checklist");menu.getMenu().add("Hôm nay");menu.getMenu().add("Chi tiêu");menu.getMenu().add("Nhật ký");menu.getMenu().add("Kiểm tra giờ");menu.getMenu().add("G\u1ee3i \u00fd d\u1ecdc tuy\u1ebfn");
            
            menu.setOnMenuItemClickListener(item->{
                String name=item.getTitle().toString();
                if(name.equals("Ngày đi/về")){if(canEditSchedule())editTripDates();else Toast.makeText(this,"Lịch trình đã khóa.",Toast.LENGTH_SHORT).show();}
                else if(name.equals("Sổ tay & checklist")){openWorkspaceTool(TripChecklistActivity.class);}
                else if(name.equals("Hôm nay"))openWorkspaceTool(TripTodayActivity.class);
                else if(name.equals("Chi tiêu"))openWorkspaceTool(TripExpensesActivity.class);
                else if(name.equals("Nhật ký"))openWorkspaceTool(TripJournalActivity.class);
                else if(name.equals("G\u1ee3i \u00fd d\u1ecdc tuy\u1ebfn"))showRouteDiscovery();else showTimeConflicts();
                return true;
            });menu.show();
        });
    }

    private void editTripDates(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,8,20,8);
        EditText start=new EditText(this),end=new EditText(this);start.setHint("Ng\u00e0y \u0111i (yyyy-MM-dd)");end.setHint("Ng\u00e0y v\u1ec1 (yyyy-MM-dd)");
        start.setText(dateOnly(currentStartDate));end.setText(dateOnly(currentEndDate));start.setSingleLine(true);end.setSingleLine(true);panel.addView(start);panel.addView(end);
        MaterialButton pickStart=new MaterialButton(this);pickStart.setText("Ch\u1ecdn ng\u00e0y \u0111i");panel.addView(pickStart);pickStart.setOnClickListener(v->chooseTripDate(start));
        MaterialButton pickEnd=new MaterialButton(this);pickEnd.setText("Ch\u1ecdn ng\u00e0y v\u1ec1");panel.addView(pickEnd);pickEnd.setOnClickListener(v->chooseTripDate(end));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Th\u1eddi gian chuy\u1ebfn \u0111i").setView(panel).setNegativeButton("H\u1ee7y",null).setPositiveButton("L\u01b0u",null).create();dialog.show();dialog.getButton(-1).setOnClickListener(v->{
            if(!canEditSchedule())return;String a=start.getText().toString().trim(),b=end.getText().toString().trim();int count=SchedulePlanningTools.days(a,b);
            if(count<1){end.setError("Ng\u00e0y h\u1ee3p l\u1ec7, t\u1ed1i \u0111a 30 ng\u00e0y.");return;}
            for(StopItem stop:stops)if(stop.dayNumber>count){end.setError("V\u1eabn c\u00f2n \u0111i\u1ec3m d\u1eebng sau ng\u00e0y "+count+"; h\u00e3y chuy\u1ec3n \u0111i\u1ec3m tr\u01b0\u1edbc.");return;}
            currentStartDate=a;currentEndDate=b;totalDays=count;if(activeDay>count)activeDay=count;dialog.dismiss();persistStopsToServer("\u0110\u00e3 l\u01b0u ng\u00e0y \u0111i/v\u1ec1.");});
    }
    private String dateOnly(String date){return date==null?"":date.length()>=10?date.substring(0,10):date;}
    private void chooseTripDate(EditText field){java.util.Calendar c=SchedulePlanningTools.date(field.getText().toString());if(c==null)c=java.util.Calendar.getInstance();new android.app.DatePickerDialog(this,(v,y,m,d)->field.setText(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d)),c.get(java.util.Calendar.YEAR),c.get(java.util.Calendar.MONTH),c.get(java.util.Calendar.DAY_OF_MONTH)).show();}
    private void openNotebook(){
        final String key="notes:"+itineraryId;final var prefs=getSharedPreferences("greensteps_trip_notebook",MODE_PRIVATE);final SchedulePlanningTools.Notebook book;
        SchedulePlanningTools.Notebook stored=null;try{stored=draftGson.fromJson(prefs.getString(key,"{}"),SchedulePlanningTools.Notebook.class);}catch(Exception ignored){} book=stored==null?new SchedulePlanningTools.Notebook():stored;if(book.checklist==null)book.checklist=new ArrayList<>();
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,10,20,10);scroll.addView(panel);
        TextView local=new TextView(this);local.setText("S\u1ed5 tay v\u00e0 checklist l\u01b0u ri\u00eang tr\u00ean thi\u1ebft b\u1ecb n\u00e0y, kh\u00f4ng \u0111\u1ed3ng b\u1ed9.");panel.addView(local);
        EditText notes=new EditText(this);notes.setMinLines(3);notes.setHint("Ghi ch\u00fa chung chuy\u1ebfn \u0111i");notes.setText(book.note);panel.addView(notes);
        LinearLayout checks=new LinearLayout(this);checks.setOrientation(LinearLayout.VERTICAL);panel.addView(checks);
        Runnable render=()->{checks.removeAllViews();for(var item:book.checklist){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);android.widget.CheckBox box=new android.widget.CheckBox(this);box.setText(item.text);box.setChecked(item.done);box.setOnCheckedChangeListener((v,checked)->item.done=checked);row.addView(box,new LinearLayout.LayoutParams(0,-2,1));MaterialButton remove=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);remove.setText("X\u00f3a");row.addView(remove);remove.setOnClickListener(v->{book.checklist.remove(item);checks.removeView(row);});checks.addView(row);}};
        EditText entry=new EditText(this);entry.setHint("Th\u00eam vi\u1ec7c c\u1ea7n l\u00e0m");entry.setSingleLine(true);panel.addView(entry);MaterialButton add=new MaterialButton(this);add.setText("+ Th\u00eam");panel.addView(add);add.setOnClickListener(v->{String text=entry.getText().toString().trim();if(!text.isEmpty()&&book.checklist.size()<100){book.checklist.add(new SchedulePlanningTools.Check(text));entry.setText("");render.run();}});render.run();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("S\u1ed5 tay chuy\u1ebfn \u0111i").setView(scroll).setNegativeButton("H\u1ee7y",null).setPositiveButton("L\u01b0u",null).create();dialog.show();dialog.getButton(-1).setOnClickListener(v->{book.note=notes.getText().toString();if(prefs.edit().putString(key,draftGson.toJson(book)).commit()){dialog.dismiss();Toast.makeText(this,"\u0110\u00e3 l\u01b0u tr\u00ean m\u00e1y",Toast.LENGTH_SHORT).show();}else Toast.makeText(this,"Ch\u01b0a l\u01b0u \u0111\u01b0\u1ee3c s\u1ed5 tay",Toast.LENGTH_SHORT).show();});
    }
    private int stopGap(StopItem a,StopItem b){String type=meta(a,"type");return SchedulePlanningTools.gap(type,a.lat,a.lng,b.lat,b.lng);}
    private String healthId(StopItem s){return com.greensteps.mobile.data.local.TripStopIdentity.canonical(s.metadata.get("stopId"));}
    private String healthEnd(StopItem s){return meta(s,"endTime","end_time","endAt","fixedEnd");}
    private boolean healthProtected(StopItem s){return protectedRouteStop(s)||!com.greensteps.mobile.util.CompatText.isBlank(healthEnd(s));}
    private List<ScheduleHealthLogic.Stop> healthRows(){
        List<ScheduleHealthLogic.Stop> rows=new ArrayList<>();
        for(int i=0;i<stops.size();i++){
            StopItem s=stops.get(i),next=null;for(int n=i+1;n<stops.size();n++)if(stops.get(n).dayNumber==s.dayNumber){next=stops.get(n);break;}
            boolean located=DayRouteOptimizer.valid(s.lat,s.lng);
            int gap=next!=null&&next.dayNumber==s.dayNumber&&located&&DayRouteOptimizer.valid(next.lat,next.lng)?stopGap(s,next):0;
            rows.add(new ScheduleHealthLogic.Stop(healthId(s),s.dayNumber,s.title,s.time,meta(s,"durationMinutes","durationMin","duration_minutes","duration_min","dwellMinutes","dwell_minutes","stayMinutes","stay_minutes"),healthEnd(s),located,healthProtected(s),gap,SchedulePlanningTools.gap(meta(s,"type"),null,null,null,null)-15));
        }
        return rows;
    }
    private String healthScope(){
        var session=new com.greensteps.mobile.data.local.SessionManager(this);
        return (localDraft?"local:":"cloud:")+itineraryId+":"+(session.isLoggedIn()?"account:"+myId():"guest");
    }
    private boolean healthAccess(){
        if(!localDraft)return accountMatches();
        var session=new com.greensteps.mobile.data.local.SessionManager(this);
        return new com.greensteps.mobile.data.local.LocalTourDraftStore(this).workspaceAccessible(itineraryId,session.isLoggedIn()?myId():null);
    }
    private boolean healthCurrent(int day,String fingerprint,String scope){
        return !isFinishing()&&!isDestroyed()&&canEditSchedule()&&!dirty&&healthAccess()&&activeDay==day&&scope.equals(healthScope())&&fingerprint.equals(aiSnapshot().fingerprint());
    }
    private String healthIssue(ScheduleHealthLogic.Finding f){
        String point="Ng\u00e0y "+f.first().day()+": "+f.first().title();
        return switch(f.kind()){
            case OVERLAP -> point+" v\u00e0 "+f.second().title()+" tr\u00f9ng kho\u1ea3ng gi\u1edd \u0111\u00e3 nh\u1eadp.";
            case SIMULTANEOUS_UNKNOWN -> point+" v\u00e0 "+f.second().title()+" c\u00f9ng gi\u1edd; ch\u01b0a \u0111\u1ee7 th\u1eddi l\u01b0\u1ee3ng \u0111\u1ec3 k\u1ebft lu\u1eadn.";
            case TIME_MISSING -> point+" ch\u01b0a nh\u1eadp gi\u1edd.";
            case TIME_INVALID -> point+" gi\u1edd kh\u00f4ng h\u1ee3p l\u1ec7.";
            case DURATION_MISSING -> point+" ch\u01b0a c\u00f3 th\u1eddi l\u01b0\u1ee3ng ho\u1eb7c gi\u1edd k\u1ebft th\u00fac.";
            case DURATION_INVALID -> point+" th\u1eddi l\u01b0\u1ee3ng/gi\u1edd k\u1ebft th\u00fac ch\u01b0a h\u1ee3p l\u1ec7 ho\u1eb7c kh\u00f4ng kh\u1edbp.";
            case DAY_OVERFLOW -> point+" th\u1eddi l\u01b0\u1ee3ng v\u01b0\u1ee3t ng\u00e0y; c\u1ea7n ki\u1ec3m tra.";
            case LOCATION_MISSING -> point+" ch\u01b0a c\u00f3 t\u1ecda \u0111\u1ed9 h\u1ee3p l\u1ec7.";
            case PROTECTED -> point+" \u0111\u01b0\u1ee3c gi\u1eef nguy\u00ean (c\u1ed1 \u0111\u1ecbnh, d\u1ecbch v\u1ee5 ho\u1eb7c li\u00ean k\u1ebft \u0111\u1eb7t ch\u1ed7).";
        };
    }
    private String healthBlock(ScheduleHealthLogic.Block block){
        return switch(block){
            case EMPTY -> "Ch\u01b0a c\u00f3 \u0111i\u1ec3m \u0111\u1ec3 ki\u1ec3m tra.";
            case INVALID_TIME -> "C\u1ea7n c\u00f3 gi\u1edd h\u1ee3p l\u1ec7 c\u1ee7a c\u00e1c \u0111i\u1ec3m.";
            case INVALID_DURATION -> "C\u1ea7n ki\u1ec3m tra th\u1eddi l\u01b0\u1ee3ng/gi\u1edd k\u1ebft th\u00fac kh\u00f4ng h\u1ee3p l\u1ec7.";
            case INVALID_LOCATION -> "C\u1ea7n c\u00f3 t\u1ecda \u0111\u1ed9 h\u1ee3p l\u1ec7 \u0111\u1ec3 \u01b0\u1edbc t\u00ednh.";
            case INVALID_ID -> "Kh\u00f4ng x\u00e1c \u0111\u1ecbnh duy nh\u1ea5t \u0111\u01b0\u1ee3c \u0111i\u1ec3m d\u1eebng. H\u00e3y m\u1edf l\u1ea1i l\u1ecbch.";
            case PROTECTED -> "Kh\u00f4ng th\u1ec3 \u0111\u1ec1 xu\u1ea5t an to\u00e0n m\u00e0 v\u1eabn gi\u1eef \u0111i\u1ec3m c\u1ed1 \u0111\u1ecbnh v\u00e0 \u0111\u1eb7t ch\u1ed7.";
            case OVERFLOW -> "\u0110\u1ec1 xu\u1ea5t v\u01b0\u1ee3t gi\u1edbi h\u1ea1n ng\u00e0y.";
            case NONE -> "Kh\u00f4ng c\u00f3 gi\u1edd c\u1ea7n \u0111\u1ed5i theo c\u00e1ch \u01b0\u1edbc t\u00ednh hi\u1ec7n t\u1ea1i.";
        };
    }
    private void showTimeConflicts(){
        if(!loaded||!healthAccess())return;
        int day=activeDay;String fingerprint=aiSnapshot().fingerprint(),scope=healthScope();
        var audit=ScheduleHealthLogic.audit(healthRows(),day);
        StringBuilder report=new StringBuilder(day==0?"To\u00e0n b\u1ed9 l\u1ecbch tr\u00ecnh":"Ng\u00e0y "+day);
        long overlaps=audit.findings().stream().filter(f->f.kind()==ScheduleHealthLogic.Kind.OVERLAP).count();
        report.append("\n\n").append(overlaps==0?"Kh\u00f4ng ph\u00e1t hi\u1ec7n tr\u00f9ng gi\u1edd \u0111\u00e3 x\u00e1c minh.":"Tr\u00f9ng gi\u1edd \u0111\u00e3 x\u00e1c minh: "+overlaps+" c\u1eb7p.");
        report.append("\nCh\u1ec9 so s\u00e1nh kho\u1ea3ng gi\u1edd \u0111\u00e3 nh\u1eadp trong c\u00f9ng ng\u00e0y. Kh\u00f4ng ki\u1ec3m ch\u1ee9ng giao th\u00f4ng, gi\u1edd m\u1edf c\u1eeda ho\u1eb7c t\u00ecnh tr\u1ea1ng \u0111\u1eb7t ch\u1ed7.\n\n");
        List<ScheduleHealthLogic.Finding> findings=new ArrayList<>(audit.findings());
        findings.sort(java.util.Comparator.comparingInt(f->f.kind()==ScheduleHealthLogic.Kind.OVERLAP?0:f.kind()==ScheduleHealthLogic.Kind.SIMULTANEOUS_UNKNOWN?1:2));
        for(int i=0;i<Math.min(100,findings.size());i++)report.append("\u2022 ").append(healthIssue(findings.get(i))).append('\n');
        if(findings.size()>100)report.append("\u2026 c\u00f2n ").append(findings.size()-100).append(" m\u1ee5c. Ch\u1ecdn t\u1eebng ng\u00e0y \u0111\u1ec3 ki\u1ec3m tra.\n");
        report.append("\n");
        boolean editable=healthCurrent(day,fingerprint,scope);
        if(!editable)report.append("Ch\u1ec9 xem. L\u1ecbch \u0111ang kh\u00f3a, ch\u01b0a l\u01b0u ho\u1eb7c ch\u01b0a c\u00f3 quy\u1ec1n s\u1eeda.");
        else if(audit.changes().isEmpty())report.append(healthBlock(audit.block()));
        else report.append("C\u00f3 ").append(audit.changes().size()).append(" gi\u1edd linh ho\u1ea1t c\u00f3 th\u1ec3 xem \u0111\u1ec1 xu\u1ea5t \u01b0\u1edbc t\u00ednh. Ch\u01b0a thay \u0111\u1ed5i l\u1ecbch.");
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Ki\u1ec3m tra gi\u1edd").setMessage(report.toString()).setNegativeButton("\u0110\u00f3ng",null);
        if(editable&&!audit.changes().isEmpty())dialog.setPositiveButton("Xem \u0111\u1ec1 xu\u1ea5t",(d,w)->previewTimeSuggestion(day,fingerprint,scope,audit.changes()));
        dialog.show();
    }
    private void staleHealth(){Toast.makeText(this,"L\u1ecbch \u0111\u00e3 thay \u0111\u1ed5i, b\u1ecb kh\u00f3a ho\u1eb7c \u0111ang \u0111\u1ed3ng b\u1ed9. H\u00e3y ki\u1ec3m tra l\u1ea1i.",Toast.LENGTH_LONG).show();}
    private void previewTimeSuggestion(int day,String fingerprint,String scope,List<ScheduleHealthLogic.Change> changes){
        if(!healthCurrent(day,fingerprint,scope)){staleHealth();return;}
        StringBuilder body=new StringBuilder("\u01af\u1edbc t\u00ednh theo lo\u1ea1i ho\u1ea1t \u0111\u1ed9ng v\u00e0 kho\u1ea3ng c\u00e1ch \u0111\u01b0\u1eddng chim bay; kh\u00f4ng ph\u1ea3i th\u1eddi gian Google Maps. Th\u1eddi l\u01b0\u1ee3ng ch\u01b0a nh\u1eadp \u0111\u01b0\u1ee3c \u01b0\u1edbc t\u00ednh. Gi\u1eef th\u1ee9 t\u1ef1, ng\u00e0y v\u00e0 t\u1ea5t c\u1ea3 \u0111i\u1ec3m c\u1ed1 \u0111\u1ecbnh.\n\nTr\u01b0\u1edbc \u2192 Sau\n");
        for(var c:changes)body.append("Ng\u00e0y ").append(c.day()).append(" \u00b7 ").append(c.title()).append("\n").append(c.before()).append(" \u2192 ").append(c.after()).append("\n");
        new AlertDialog.Builder(this).setTitle("Xem tr\u01b0\u1edbc gi\u1edd \u01b0\u1edbc t\u00ednh").setMessage(body.toString()).setNegativeButton("Gi\u1eef l\u1ecbch c\u0169",null).setPositiveButton("\u00c1p d\u1ee5ng \u01b0\u1edbc t\u00ednh",(d,w)->applyTimeSuggestion(day,fingerprint,scope,changes)).show();
    }
    private Map<String,StopItem> healthTargets(List<ScheduleHealthLogic.Change> changes,boolean undo){
        Map<String,StopItem> found=new HashMap<>();
        for(var c:changes){
            StopItem target=null;
            for(StopItem s:stops)if(c.id().equals(healthId(s))){if(target!=null)return null;target=s;}
            if(target==null||target.dayNumber!=c.day()||healthProtected(target)||!java.util.Objects.equals(undo?c.after():c.before(),target.time))return null;
            found.put(c.id(),target);
        }
        return found;
    }
    private void applyTimeSuggestion(int day,String fingerprint,String scope,List<ScheduleHealthLogic.Change> changes){
        if(!healthCurrent(day,fingerprint,scope)||!changes.equals(ScheduleHealthLogic.audit(healthRows(),day).changes())){staleHealth();return;}
        var targets=healthTargets(changes,false);if(targets==null){staleHealth();return;}
        for(var c:changes)targets.get(c.id()).time=c.after();
        String applied=aiSnapshot().fingerprint();
        pendingRouteUndo=()->{
            if(!healthCurrent(day,applied,scope))return;
            showUndo("\u0110\u00e3 l\u01b0u gi\u1edd \u0111\u1ec1 xu\u1ea5t",()->{
                if(!healthCurrent(day,applied,scope)){staleHealth();return;}
                var current=healthTargets(changes,true);if(current==null){staleHealth();return;}
                for(var c:changes)current.get(c.id()).time=c.before();
                persistStopsToServer("\u0110\u00e3 ho\u00e0n t\u00e1c gi\u1edd \u0111\u1ec1 xu\u1ea5t.");
            });
        };
        persistStopsToServer("\u0110\u00e3 \u00e1p d\u1ee5ng gi\u1edd \u01b0\u1edbc t\u00ednh.");
    }


    private void persistStopsToServer(String successMsg) {
        if(cloudReadOnly||paid||cloudConflict)return;
        if(!queuedResave&&undoBar!=null){undoBar.dismiss();undoBar=null;}
        binding.tvScheduleSaveState.setText("Đang lưu…");
        double totalCost = 0;
        double totalCarbon = 0;
        int maxDay = Math.max(1, totalDays);
        for (StopItem s : stops) {
            totalCost += s.cost;
            if (s.carbon != null) totalCarbon += s.carbon;
            if (s.dayNumber > maxDay) maxDay = s.dayNumber;
        }

        stops.sort(java.util.Comparator.comparingInt(stop -> stop.dayNumber));
        List<List<Map<String, Object>>> daysData = new ArrayList<>();
        for (int i = 0; i < maxDay; i++) daysData.add(new ArrayList<>());
        Set<String> stopIds=new HashSet<>();
        for(StopItem stop:stops){String sid=com.greensteps.mobile.data.local.TripStopIdentity.canonical(stop.metadata.get("stopId"));if(sid==null)sid=com.greensteps.mobile.data.local.TripStopIdentity.canonical(stop.metadata.get("stop_id"));if(sid==null||!stopIds.add(sid)){do{sid=com.greensteps.mobile.data.local.TripStopIdentity.newId();}while(!stopIds.add(sid));}stop.metadata.put("stopId",sid);}
        for (StopItem s : stops) {
            int idx = Math.max(0, Math.min(maxDay - 1, s.dayNumber - 1));
            Map<String, Object> act = new HashMap<>(s.metadata);
            act.put("stopId",com.greensteps.mobile.data.local.TripStopIdentity.canonical(s.metadata.get("stopId")));
            act.put("title", s.title);
            act.put("name", s.title);
            act.put("day", s.dayNumber);
            act.put("time", s.time);
            act.put("cost", s.cost);
            if (s.carbon != null) act.put("carbon", s.carbon);
            act.put("address", s.location);
            if (s.lat != null && s.lng != null) {
                act.put("lat", s.lat);
                act.put("lng", s.lng);
            }
            daysData.get(idx).add(act);
        }

        refreshSummaryAndList(totalCost, totalCarbon);

        if (itineraryId == null) return;
        FullApiModels.SaveItineraryRequest req = new FullApiModels.SaveItineraryRequest(
                itineraryId, currentTitle, currentDestination, maxDay, totalCost, totalCarbon, daysData);
        req.imageUrl = itineraryCoverUrl;
        req.startDate = currentStartDate;
        req.endDate = currentEndDate;
        dirty = true;
        binding.btnPayScheduleWallet.setEnabled(false);
        if (localDraft) {
            boolean ok = new com.greensteps.mobile.data.local.LocalTourDraftStore(this).save(req);
            dirty = !ok;
            binding.btnPayScheduleWallet.setEnabled(loaded);
            if(ok){binding.tvScheduleSaveState.setText("Đã lưu trên máy");deliverRouteUndo();}
            else {
                binding.tvScheduleSaveState.setText("Chưa lưu · Thử lại");
                com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),
                    "Chưa lưu được bản nháp.",com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE)
                    .setAction("Thử lại",v -> persistStopsToServer("Đã lưu lịch trình.")).show();
            }
            return;
        }
        if (saving || !loaded || !accountMatches()) return;
        workingCloudSave=req;
        if(pendingCloudSave==null){
            if(cloudRevision==null&&!ScheduleCollaboration.isOwner(latestDetail,myId())){cloudConflict=true;saveCloudRecovery();showCloudConflict();return;}
            req.baseRevision=cloudRevision;req.opId=java.util.UUID.randomUUID().toString();pendingCloudSave=req;
        }
        saveCloudRecovery();
        sendPendingCloudSave();
    }

    private void sendPendingCloudSave(){
        if(pendingCloudSave==null||saving||!accountMatches())return;
        final FullApiModels.SaveItineraryRequest req=pendingCloudSave;final String account=cloudAccount;
        saving=true;dirty=false;
        binding.tvScheduleSaveState.setText("Đang đồng bộ…");refreshDayPicker();binding.btnAddStop.setEnabled(false);binding.btnAskItineraryAi.setEnabled(false);binding.btnPayScheduleWallet.setEnabled(false);
        ApiClient.get(this).saveItinerary(req).enqueue(new Callback<>(){
            public void onResponse(Call<BookingModels.BasicResponse> call,Response<BookingModels.BasicResponse> response){
                if(isDestroyed()||!account.equals(myId()))return;
                saving=false;
                if(response.code()==401||response.code()==403){dirty=true;saveCloudRecovery();invalidateAccess();return;}
                if(response.code()==409||response.code()==423){cloudConflict=true;dirty=true;saveCloudRecovery();showCloudConflict();return;}
                if(!response.isSuccessful()||response.body()==null||!response.body().success){failedSave();return;}
                cloudRevision=response.body().revision;
                pendingCloudSave=null;workingCloudSave=null;saveCloudRecovery();dirty=false;
                if(Boolean.TRUE.equals(response.body().merged)||Boolean.TRUE.equals(response.body().duplicate)){loaded=false;binding.tvScheduleSaveState.setText("Đang tải bản đã hợp nhất");loadDetail();return;}
                var detail=com.greensteps.mobile.data.local.TripHubData.local(req);
                new com.greensteps.mobile.data.local.TripHubCache(ScheduleEditorActivity.this).write("account:"+account,"detail:"+req.id,detail);
                com.greensteps.mobile.util.TripReminders.refreshRemoteTrip(ScheduleEditorActivity.this,"account:"+account,req.id,detail);
                binding.tvScheduleSaveState.setText("Đã đồng bộ");binding.btnPayScheduleWallet.setEnabled(loaded);
                refreshDayPicker();notifyStopsChanged();binding.btnAskItineraryAi.setEnabled(canEditSchedule());binding.btnAddStop.setEnabled(canEditSchedule());
                if(cloudRevision==null)loadDetail();else deliverRouteUndo();
            }
            public void onFailure(Call<BookingModels.BasicResponse> call,Throwable error){if(!isDestroyed()&&account.equals(myId())){saving=false;failedSave();}}
            private void failedSave(){
                dirty=true;saveCloudRecovery();binding.tvScheduleSaveState.setText("Chưa đồng bộ · Chạm để thử lại");binding.btnPayScheduleWallet.setEnabled(false);
                refreshDayPicker();binding.btnAskItineraryAi.setEnabled(false);binding.btnAddStop.setEnabled(false);
                com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),"Thay đổi chưa đồng bộ. Giữ bản lưu trên máy.",com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE)
                    .setAction("Thử lại",v->sendPendingCloudSave()).show();
            }
        });
    }
    private void showCloudConflict(){
        if(isFinishing()||isDestroyed())return;
        binding.tvScheduleSaveState.setText("Có xung đột phiên bản");
        refreshDayPicker();binding.btnAddStop.setEnabled(false);binding.btnAskItineraryAi.setEnabled(false);binding.btnPayScheduleWallet.setEnabled(false);
        new AlertDialog.Builder(this).setTitle("Không thể ghi đè lịch máy chủ")
            .setMessage("Lịch đã thay đổi hoặc máy chủ chưa hỗ trợ phiên bản. Giữ thay đổi thành bản nháp riêng rồi tải lịch chung mới nhất.")
            .setNegativeButton("Để sau",null).setPositiveButton("Giữ bản nháp và tải mới",(d,w)->recoverAsLocalCopy()).show();
    }
    private void recoverAsLocalCopy(){
        pendingRouteUndo=null;
        FullApiModels.SaveItineraryRequest source=workingCloudSave!=null?workingCloudSave:pendingCloudSave;
        if(source!=null){
            var copy=draftGson.fromJson(draftGson.toJson(source),FullApiModels.SaveItineraryRequest.class);
            copy.id="iti_"+java.util.UUID.randomUUID();copy.name=currentTitle+" (Bản sao chưa đồng bộ)";copy.opId=null;copy.baseRevision=null;
            if(!new com.greensteps.mobile.data.local.LocalTourDraftStore(this).saveForAccount(copy,myId())){Toast.makeText(this,"Chưa tạo được bản nháp riêng.",Toast.LENGTH_LONG).show();return;}
        }
        pendingCloudSave=null;workingCloudSave=null;dirty=false;cloudConflict=false;saveCloudRecovery();loadDetail();
    }

    private void refreshSummaryAndList(double cost, double carbon) {
        binding.tvSchedMetrics.setText("Chi phí dự kiến: " + FormatUtils.formatVnd(cost));
        binding.tvBottomTotalCost.setText(FormatUtils.money(cost));
        boolean complete = !stops.isEmpty();
        for (StopItem stop : stops) if (stop.carbon == null) complete = false;
        binding.tvBottomCarbon.setText(complete ? String.format(Locale.getDefault(), "%.1f kg CO₂", carbon) : "Chưa đủ dữ liệu CO₂");
        binding.tvSchedActivities.setText(FormatUtils.safeText(currentDestination,"Đa điểm")+" · "+totalDays+" ngày · "+stops.size()+" điểm dừng");
        binding.editorCoverTitle.setText(currentTitle);
        binding.btnEditorCover.setVisibility(paid||cloudReadOnly?View.GONE:View.VISIBLE);
        binding.btnEditorInvite.setVisibility(View.VISIBLE);
        binding.btnEditorInvite.setText(canManageTrip()?"+":"\u2637");
        binding.btnAskItineraryAi.setEnabled(canEditSchedule());
        binding.btnAddStop.setEnabled(canEditSchedule());
        binding.btnAddStop.setVisibility(paid||cloudReadOnly?View.GONE:View.VISIBLE);
        binding.btnEditorSearch.setEnabled(canEditSchedule());
        loadCover();
        refreshDayPicker();
        notifyStopsChanged();
        loadStoredStopPhotos();
        if (mapMode) renderScheduleMarkersOnMap();
    }

    private int sheetDp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setupScheduleSheet() {
        scheduleSheetBehavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(binding.scheduleSheet);
        scheduleSheetBehavior.setFitToContents(false);
        scheduleSheetBehavior.setHideable(false);
        scheduleSheetBehavior.setSkipCollapsed(false);
        scheduleSheetBehavior.setDraggable(true);
        scheduleSheetBehavior.setExpandedOffset(0);
        scheduleSheetBehavior.setHalfExpandedRatio(.56f);
        scheduleSheetBehavior.setPeekHeight(sheetDp(106));
        binding.panelScheduleList.setNestedScrollingEnabled(true);
        binding.panelScheduleList.setOnScrollChangeListener((androidx.core.widget.NestedScrollView.OnScrollChangeListener)(v,x,y,oldX,oldY)->updateCompactCover());
        // Don't let the email editor near the bottom steal focus and expand/scroll
        // the sheet automatically before the guest has touched it.
        binding.scheduleSheet.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        binding.scheduleSheet.setFocusableInTouchMode(true);
        binding.scheduleSheet.requestFocus();
        binding.panelMapContainer.setVisibility(View.VISIBLE);
        binding.scheduleSheet.setVisibility(View.VISIBLE);
        Runnable cycle = () -> {
            int state = scheduleSheetBehavior.getState();
            if (state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED)
                scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
            else if (state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED)
                scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            else scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED);
        };
        binding.dayHeaderSummary.setOnClickListener(v -> cycle.run());
        binding.scheduleDragHandle.setOnClickListener(v -> cycle.run());
        binding.scheduleDragHandle.setContentDescription("Kéo lên hoặc xuống để đổi chiều cao lịch trình");
        final int initialState = isSettledSheetState(lastSettledSheetState)
                ? lastSettledSheetState : com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED;
        scheduleSheetBehavior.addBottomSheetCallback(new com.google.android.material.bottomsheet.BottomSheetBehavior.BottomSheetCallback() {
            @Override public void onStateChanged(@NonNull View sheet, int state) {
                if (isSettledSheetState(state)) {
                    if (lastSettledSheetState != state && sheet.isShown())
                        binding.btnToggleMapView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    lastSettledSheetState = state;
                    binding.btnToggleMapView.setText(state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
                            ? (legOpen()?"Xem ch\u1ec9 \u0111\u01b0\u1eddng":"Xem l\u1ecbch tr\u00ecnh") : "Xem b\u1ea3n \u0111\u1ed3");
                    updateSheetMapPadding(true);
                    applyPendingMapFocus();
                }
            }
            @Override public void onSlide(@NonNull View sheet, float slideOffset) { scheduleSheetPadding(); }
        });
        binding.editorDayHeader.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (b-t>0) scheduleSheetBehavior.setPeekHeight(b-t+sheetDp(4));
        });
        // Real control height includes search-result / locate-mode banners and font scale.
        binding.editorMapControls.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (b != ob || t != ot) scheduleSheetPadding();
        });
        binding.editorMapSheet.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if ((b-t)!=(ob-ot) || (r-l)!=(or-ol)) scheduleSheetPadding();
        });
        binding.editorMapSheet.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            lastSettledSheetState = initialState;
            scheduleSheetBehavior.setState(initialState);
            binding.btnToggleMapView.setText(initialState == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
                    ? (legOpen()?"Xem ch\u1ec9 \u0111\u01b0\u1eddng":"Xem l\u1ecbch tr\u00ecnh") : "Xem b\u1ea3n \u0111\u1ed3");
            googleMaps.start();
            scheduleSheetPadding();
        });
    }

    private boolean isSettledSheetState(int state) {
        return state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
                || state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED
                || state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED;
    }

    private void scheduleSheetPadding() {
        if (sheetPaddingScheduled) return;
        sheetPaddingScheduled = true;
        binding.editorMapSheet.postOnAnimation(() -> {
            sheetPaddingScheduled = false;
            if (isFinishing() || isDestroyed()) return;
            boolean settled = isSettledSheetState(scheduleSheetBehavior.getState());
            updateSheetMapPadding(settled);
            if (settled) applyPendingMapFocus();
        });
    }

    private void updateSheetMapPadding(boolean exact) {
        if (googleMaps == null || binding.editorMapSheet.getHeight() <= 0) return;
        int height=binding.editorMapSheet.getHeight();
        int exposed=Math.max(0,binding.scheduleSheet.getTop());
        int controls=(binding.editorMapControls.getVisibility()==View.VISIBLE?binding.editorMapControls.getBottom():0)+sheetDp(8);
        int[] padding=MapFraming.sheetPadding(height,exposed,controls,sheetDp(90));
        int top=padding[0], bottom=padding[1];
        // Coalesce drag updates to frames and avoid frequent tiny projection changes.
        int threshold=sheetDp(8);
        if(!exact && lastSheetBottom>=0&&Math.abs(lastSheetBottom-bottom)<threshold&&Math.abs(lastSheetTop-top)<threshold)return;
        if(lastSheetTop==top && lastSheetBottom==bottom) return;
        lastSheetTop=top;lastSheetBottom=bottom;
        googleMaps.setPaddingPx(top,bottom);
    }

    private void requestMapFocus(List<GeoPoint> points, float maxZoom) {
        pendingMapFocus = points.isEmpty() ? null : new ArrayList<>(points);
        managedMapFocus = pendingMapFocus;
        pendingMapZoom = maxZoom;
        scheduleSheetPadding();
    }

    private void applyPendingMapFocus() {
        if (!isSettledSheetState(scheduleSheetBehavior.getState())) return;
        // A day chosen in the expanded editor is framed when the map reappears.
        int exposed = binding.scheduleSheet.getTop();
        int usable = exposed - (binding.editorMapControls.getVisibility()==View.VISIBLE?binding.editorMapControls.getBottom():0);
        if (usable < sheetDp(100)) return;
        // Refit after the sheet settles at another height, but never fight a guest's
        // manual pan/zoom (the gesture callback clears managedMapFocus).
        if (pendingMapFocus == null && managedMapFocus != null
                && Math.abs(usable-lastFramedViewport)>sheetDp(48)) pendingMapFocus=managedMapFocus;
        if (pendingMapFocus == null) return;
        lastFramedViewport=usable;
        List<GeoPoint> points = pendingMapFocus;
        float maxZoom = pendingMapZoom;
        pendingMapFocus = null;
        int margin = Math.min(sheetDp(legOpen()?42:22), Math.max(sheetDp(8), usable/5));
        GeoPoint first = points.get(0);
        org.osmdroid.util.BoundingBox bounds = org.osmdroid.util.BoundingBox.fromGeoPoints(points);
        if (bounds.getLatNorth() > bounds.getLatSouth() && bounds.getLonEast() > bounds.getLonWest()) {
            binding.mapSchedule.zoomToBoundingBox(bounds, Motion.enabled(), margin, (double) maxZoom, null);
        } else {
            binding.mapSchedule.getController().setZoom((double) maxZoom);
            binding.mapSchedule.getController().setCenter(first);
        }
        googleMaps.bounds(points, margin, Motion.enabled(), maxZoom);
    }

    private void focusActiveDay() {
        googleMaps.selectMarker(null, null);
        List<GeoPoint> points = new ArrayList<>();
        for (StopItem stop : stops) {
            if (activeDay != 0 && stop.dayNumber != activeDay) continue;
            if (stop.lat != null && stop.lng != null) points.add(new GeoPoint(stop.lat, stop.lng));
        }
        requestMapFocus(points, points.size() == 1 ? 15.8f : 15.3f);
    }

    private void toggleMapMode(boolean showMap) {
        if(scheduleSheetBehavior==null)return;
        scheduleSheetBehavior.setState(showMap
                ? com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
                : com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        if(showMap) googleMaps.start();
        scheduleSheetPadding();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt("schedule_active_day", activeDay);
        outState.putInt("schedule_sheet_state", lastSettledSheetState);
        super.onSaveInstanceState(outState);
    }

    private void loadDetail() {
        if (itineraryId == null) return;
        if (localDraft) {
            var draft = new com.greensteps.mobile.data.local.LocalTourDraftStore(this).load(itineraryId);
            if (draft == null) {
                binding.tvSchedMetrics.setText("Không tìm thấy bản nháp trên máy.");
                return;
            }
            loaded = true;
            binding.tvScheduleSaveState.setText("Đã lưu trên máy");
            currentTitle = draft.name;
            itineraryCoverUrl=draft.imageUrl;
            loadSourceCover();
            currentDestination = draft.destination;
            totalDays = Math.max(1, draft.days);
            currentStartDate = draft.startDate; currentEndDate = draft.endDate;
            binding.tvSchedTitle.setText("Chỉnh sửa lịch trình");
            binding.btnAddStop.setEnabled(true);
            binding.btnPayScheduleWallet.setEnabled(true);
            stops.clear();
            if (draft.daysData != null) for (int day = 0; day < draft.daysData.size(); day++) {
                var rows = draft.daysData.get(day);
                if (rows != null) for (var row : rows) addStopFromJson(draftGson.toJsonTree(row), day + 1, false);
            }
            refreshSummaryAndList(draft.totalCost, draft.totalCarbon);focusRequestedStop();
            return;
        }
        if(!accountMatches()){invalidateAccess();return;}final String account=cloudAccount;int version = ++detailVersion;
        binding.tvSchedMetrics.setText("Đang tải lịch trình…");
        ApiClient.get(this).getItineraryDetail(itineraryId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.ItineraryDetailResponse> call,
                                   @NonNull Response<FullApiModels.ItineraryDetailResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    if (version != detailVersion || isDestroyed() || saving || dirty) return;
                    FullApiModels.ItineraryDetailResponse d = response.body();
                    if (d.id == null) { loadFailed(); return; }
                    if(!account.equals(myId())||!itineraryId.equals(d.id)){invalidateAccess();return;}
                    cacheAndApply(d);
                    if(collaborationPoller!=null)collaborationPoller.seen(d);
                    showRecoveryIfNeeded();
                    restoreOwnerPending();deliverRouteUndo();
                } else if(response.code()==401||response.code()==403||response.code()==404){if(account.equals(myId()))invalidateAccess();}else loadFailed();
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.ItineraryDetailResponse> call, @NonNull Throwable t) { loadFailed(); }
            private void loadFailed() {
                if (isDestroyed() || version != detailVersion) return;
                binding.tvSchedMetrics.setText("Chưa tải được lịch trình. Chạm để thử lại.");
                binding.tvSchedMetrics.setOnClickListener(v -> { if (!dirty && !saving) loadDetail(); });
            }
        });
    }

    private void cacheAndApply(FullApiModels.ItineraryDetailResponse d){
        if(!accountMatches()||d==null||!itineraryId.equals(d.id))return;
        String scope="account:"+cloudAccount;
        new com.greensteps.mobile.data.local.TripHubCache(this).saveDetail(scope,d);
        com.greensteps.mobile.util.TripReminders.refreshRemoteTrip(this,scope,d.id,com.greensteps.mobile.data.local.TripHubData.remote(d));
        applyServerDetail(d);
    }
    private void showRecoveryIfNeeded(){
        if(!accountMatches()||pendingCloudSave!=null||cloudConflict)return;
        CloudRecovery recovery=new com.greensteps.mobile.data.local.TripHubCache(this).read("account:"+cloudAccount,"editor-recovery:"+itineraryId,CloudRecovery.class);
        if(recovery==null||(recovery.pending==null&&recovery.working==null))return;
        pendingCloudSave=recovery.pending;workingCloudSave=recovery.working;cloudConflict=true;dirty=true;showCloudConflict();
    }
    private boolean writeOwnerPending(ScheduleCollaboration.OwnerMutation mutation){
        return accountMatches()&&new com.greensteps.mobile.data.local.TripHubCache(this).writeChecked("account:"+cloudAccount,"owner-mutation:"+itineraryId,mutation==null?new ScheduleCollaboration.OwnerMutation():mutation);
    }
    private void beginOwnerMutation(ScheduleCollaboration.OwnerMutation mutation){
        if(mutation==null||!mutation.valid()||!canEditSchedule()||!canManageTrip()||localDraft||dirty||pendingCloudSave!=null||latestDetail==null||!"draft".equals(latestDetail.status)){
            Toast.makeText(this,"Hãy lưu lịch trình và kiểm tra quyền trước khi thao tác.",Toast.LENGTH_LONG).show();return;
        }
        if(!java.util.Objects.equals(mutation.baseRevision,cloudRevision)){
            Toast.makeText(this,"Lịch trình vừa thay đổi. Đang tải bản mới để bạn xác nhận lại.",Toast.LENGTH_LONG).show();loadDetail();return;
        }
        boolean transfer="transfer".equals(mutation.kind);
        new AlertDialog.Builder(this).setTitle(transfer?"Chuyển quyền chủ chuyến đi?":"Hoàn tác thay đổi gần nhất?")
            .setMessage(transfer?"Chuyển toàn bộ quyền quản lý cho "+mutation.label+". Bạn sẽ trở thành thành viên có quyền chỉnh sửa, không còn là chủ chuyến đi.":"Hoàn tác thay đổi gần nhất về bản "+mutation.label+". Máy chủ tạo phiên bản mới, giữ lịch sử cũ. Chỉ thực hiện nếu bản hiện tại chưa thay đổi.")
            .setNegativeButton("Hủy",null).setPositiveButton("Xác nhận",(d,w)->{
                if(!canEditSchedule()||!canManageTrip()||dirty||pendingCloudSave!=null||!java.util.Objects.equals(mutation.baseRevision,cloudRevision)){Toast.makeText(this,"Lịch hoặc quyền đã thay đổi. Vui lòng thử lại.",Toast.LENGTH_LONG).show();return;}
                if(!writeOwnerPending(mutation)){Toast.makeText(this,"Không lưu được yêu cầu khôi phục thao tác. Chưa gửi lên máy chủ.",Toast.LENGTH_LONG).show();return;}
                pendingOwnerMutation=mutation;sendOwnerMutation();
            }).show();
    }
    private void setOwnerPendingUi(){
        binding.tvScheduleSaveState.setText(saving?"Đang xử lý quyền / khôi phục":"Chưa xác nhận thao tác • Chạm để thử lại");
        binding.btnPayScheduleWallet.setEnabled(false);binding.btnAddStop.setEnabled(false);binding.btnAskItineraryAi.setEnabled(false);binding.btnEditorSearch.setEnabled(false);
        refreshDayPicker();notifyStopsChanged();
    }
    private void restoreOwnerPending(){
        if(!accountMatches()||pendingOwnerMutation!=null)return;
        ScheduleCollaboration.OwnerMutation saved=new com.greensteps.mobile.data.local.TripHubCache(this).read("account:"+cloudAccount,"owner-mutation:"+itineraryId,ScheduleCollaboration.OwnerMutation.class);
        if(saved!=null&&saved.valid()){pendingOwnerMutation=saved;setOwnerPendingUi();if(!cloudConflict&&!dirty)showOwnerRetry();}
    }
    private void showOwnerRetry(){
        if(pendingOwnerMutation==null||saving||dirty||cloudConflict||!accountMatches())return;
        var mutation=pendingOwnerMutation;
        new AlertDialog.Builder(this).setTitle("Chưa xác nhận kết quả")
            .setMessage(("transfer".equals(mutation.kind)?"Chuyển quyền cho ":"Khôi phục bản ")+mutation.label+". Thử lại chính yêu cầu trước đó sẽ không tạo thêm thao tác.")
            .setNegativeButton("Để sau",null).setPositiveButton("Thử lại",(d,w)->sendOwnerMutation()).show();
    }
    private void sendOwnerMutation(){
        var mutation=pendingOwnerMutation;if(mutation==null||!mutation.valid()||saving||dirty||cloudConflict||!accountMatches())return;
        final String id=itineraryId,account=cloudAccount;saving=true;setOwnerPendingUi();
        var req="transfer".equals(mutation.kind)?ApiClient.get(this).transferTrip(id,mutation.body()):ApiClient.get(this).restoreTrip(id,mutation.body());
        req.enqueue(new Callback<BookingModels.BasicResponse>(){
            public void onResponse(Call<BookingModels.BasicResponse> call,Response<BookingModels.BasicResponse> response){
                if(isDestroyed()||!account.equals(myId())||!id.equals(itineraryId)||pendingOwnerMutation!=mutation)return;
                saving=false;var body=response.body();boolean success=response.isSuccessful()&&body!=null&&body.success&&body.revision!=null;
                int code=response.code();boolean rejected=code>=400&&code<500&&code!=408&&code!=429||code==501;
                if(success||rejected){
                    if(!writeOwnerPending(null)){setOwnerPendingUi();Toast.makeText(ScheduleEditorActivity.this,"Chưa ghi được trạng thái xử lý trên máy; thử lại yêu cầu cũ để xác nhận.",Toast.LENGTH_LONG).show();return;}
                    pendingOwnerMutation=null;loaded=false;
                    Toast.makeText(ScheduleEditorActivity.this,success?"Máy chủ đã xác nhận. Đang tải lại lịch và quyền.":code==409?"Phiên bản đã thay đổi. Chưa thực hiện; hãy xem lại lịch trước khi thử.":"Máy chủ chưa chấp nhận hoặc chưa hỗ trợ thao tác. Đang kiểm tra lại lịch.",Toast.LENGTH_LONG).show();
                    loadDetail();return;
                }
                setOwnerPendingUi();showOwnerRetry();
            }
            public void onFailure(Call<BookingModels.BasicResponse> call,Throwable error){
                if(isDestroyed()||!account.equals(myId())||!id.equals(itineraryId)||pendingOwnerMutation!=mutation)return;
                saving=false;setOwnerPendingUi();showOwnerRetry();
            }
        });
    }
    private void applyServerDetail(FullApiModels.ItineraryDetailResponse d){
        if(d==null||d.id==null||dirty||saving||isDestroyed())return;
        latestDetail=d;cloudRevision=d.revision;cloudReadOnly=!ScheduleCollaboration.mayEdit(d,myId());
        loaded = true;
                    binding.tvScheduleSaveState.setText(cloudReadOnly?"Ch\u1ec9 xem":"Đã đồng bộ");
                    paid = "deposited".equals(d.status) || "completed".equals(d.status);
                    binding.btnAddStop.setEnabled(!cloudReadOnly);
                    binding.btnPayScheduleWallet.setEnabled(true);
                    if(!canPayTrip())binding.btnPayScheduleWallet.setText("Xem chi ph\u00ed");
                    else if (paid) binding.btnPayScheduleWallet.setText("Đã đặt cọc");
                    currentTitle = d.getDisplayTitle();
                    itineraryCoverUrl=d.imageUrl;
                    currentStartDate = d.startDate; currentEndDate = d.endDate;
                    if (d.destination != null && !d.destination.isEmpty()) currentDestination = d.destination;
                    binding.tvSchedTitle.setText("Chỉnh sửa lịch trình");
                    try {
                        if (d.days != null) totalDays = Math.max(1, Integer.parseInt(d.days.replaceAll("[^0-9]", "")));
                    } catch (Exception ignored) {}

                    double cost = d.totalCost != null ? d.totalCost : 0;
                    double carbon = d.totalCarbon != null ? d.totalCarbon : 0;

                    stops.clear();
                    if (d.daysData != null && !d.daysData.isEmpty()) {
                        for (int dayIdx = 0; dayIdx < d.daysData.size(); dayIdx++) {
                            List<JsonElement> dayList = d.daysData.get(dayIdx);
                            if (dayList == null) continue;
                            for (JsonElement el : dayList) {
                                addStopFromJson(el, dayIdx + 1, false);
                            }
                        }
                    } else if (d.activities != null) {
                        for (JsonElement el : d.activities) {
                            addStopFromJson(el, 1, true);
                        }
                    }
                    refreshSummaryAndList(cost, carbon);focusRequestedStop();
    }

    private void addStopFromJson(JsonElement el, int defaultDay, boolean flat) {
        if (el == null || !el.isJsonObject()) return;
        JsonObject obj = el.getAsJsonObject();
        StopItem item = new StopItem();
        if (localDraft) {
            for (var entry : obj.entrySet()) item.metadata.put(entry.getKey(), entry.getValue());
        } else for (String key : new String[]{"stopId","stop_id","id","type","is_shared","is_partner","isShared","isPartner","description","icon","img","image","image_url","imageUrl","photoUrl","photo_url","thumbnail","photos","images","gallery","serviceId","service_id","greenServiceId","placeId","place_id","rating","reviews","provider","source","note","bookingId","booking_id","reservationId","reservation_id","orderId","order_id","bookingStatus","booking_status","booking","reservation","fixedTime","fixed_time","isFixed","locked","timeLocked","time_locked","appointment","appointmentTime","appointment_time","reservationTime","reservation_time","startAt","endAt","timeWindow","time_window","time_window_start","time_window_end","fixedStart","fixedEnd","earliestTime","latestTime","checkIn","checkOut","durationMinutes","durationMin","duration_minutes","duration_min","dwellMinutes","dwell_minutes","stayMinutes","stay_minutes"})
            if (obj.has(key)) item.metadata.put(key, obj.get(key));
        String sid=com.greensteps.mobile.data.local.TripStopIdentity.canonical(obj.get("stopId"));
        if(sid==null)sid=com.greensteps.mobile.data.local.TripStopIdentity.canonical(obj.get("stop_id"));
        item.metadata.put("stopId",sid==null?com.greensteps.mobile.data.local.TripStopIdentity.newId():sid);
        item.dayNumber = defaultDay;
        if (flat && obj.has("day") && !obj.get("day").isJsonNull()) {
            try { item.dayNumber = Math.max(1, obj.get("day").getAsInt()); } catch (Exception ignored) {}
        }
        item.day = "Ngày " + item.dayNumber;
        item.time = obj.has("time") && !obj.get("time").isJsonNull() ? obj.get("time").getAsString() : "09:00";
        if (obj.has("name") && !obj.get("name").isJsonNull()) item.title = obj.get("name").getAsString();
        else if (obj.has("title") && !obj.get("title").isJsonNull()) item.title = obj.get("title").getAsString();
        if (obj.has("address") && obj.get("address").isJsonPrimitive()) item.location = obj.get("address").getAsString();
        else if (obj.has("destination") && !obj.get("destination").isJsonNull()) item.location = obj.get("destination").getAsString();
        else item.location = currentDestination;
        if (obj.has("cost") && !obj.get("cost").isJsonNull()) {
            try { item.cost = obj.get("cost").getAsDouble(); } catch (Exception ignored) {}
        }
        if (obj.has("carbon") && !obj.get("carbon").isJsonNull()) {
            try { item.carbon = obj.get("carbon").getAsDouble(); } catch (Exception ignored) {}
        }
        if (obj.has("lat") && !obj.get("lat").isJsonNull() && obj.has("lng") && !obj.get("lng").isJsonNull()) {
            try {
                item.lat = obj.get("lat").getAsDouble();
                item.lng = obj.get("lng").getAsDouble();
            } catch (Exception ignored) {}
        }
        stops.add(item);
    }

    private void centerScheduleMap(GeoPoint point) {
        requestMapFocus(Collections.singletonList(point), 16f);
    }

    private boolean locateStopAt(GeoPoint point){
        if(locatingStop==null)return false;
        StopItem target=locatingStop;
        if(!stops.contains(target)||!canEditSchedule()){cancelMapEdit(true);return true;}
        target.lat=point.getLatitude();target.lng=point.getLongitude();
        target.location=String.format(Locale.US,"Vị trí đã ghim (%.5f, %.5f)",target.lat,target.lng);
        cancelMapEdit(true);
        persistStopsToServer("Đã cập nhật tọa độ.");
        return true;
    }

    private void renderScheduleMarkersOnMap() {
        binding.mapSchedule.getOverlays().clear();
        List<GoogleMapsRenderer.Pin> nativePins = new ArrayList<>();

        // Click-to-locate overlay (Group 5)
        binding.mapSchedule.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                return locateStopAt(p);
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                return false;
            }
        }));

        List<FullApiModels.LatLngPoint> routePts = new ArrayList<>();
        StringBuilder routeKey = new StringBuilder().append(activeDay);
        int idx = 1;
        for (StopItem s : stops) {
            if (activeDay != 0 && s.dayNumber != activeDay) continue;
            if (s.lat == null || s.lng == null) {
                idx++;
                continue;
            }
            GeoPoint gp = new GeoPoint(s.lat, s.lng);
            routeKey.append('|').append(s.lat).append(',').append(s.lng);
            routePts.add(new FullApiModels.LatLngPoint(s.lat, s.lng));

            Marker m = new Marker(binding.mapSchedule);
            m.setPosition(gp);
            m.setTitle(s.title);
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            int order=idx++;
            var stopIcon = MapMarkerHelper.createNumberedPin(this, order, s.title);
            m.setIcon(stopIcon);
            Runnable showStop = () -> {
                if (locateStopAt(gp)) return;
                FullApiModels.MapPlaceItem fake = new FullApiModels.MapPlaceItem();
                fake.title = s.title;
                fake.address = s.location;
                fake.lat = s.lat;
                fake.lng = s.lng;
                fake.hours = "Khung giờ: " + s.time;
                openPlaceDetailSheet(fake, true);
            };
            m.setOnMarkerClickListener((marker, mapView) -> { showStop.run(); return true; });
            binding.mapSchedule.getOverlays().add(m);
            nativePins.add(new GoogleMapsRenderer.Pin(gp, order+". "+s.time+" · "+s.title, stopIcon, showStop));
        }

        // Render Explore & Search pins from Backend /api/maps/*
        List<FullApiModels.MapPlaceItem> extraPins = new ArrayList<>(searchPins);
        for (FullApiModels.MapPlaceItem pp : popularPlaces) {
            if ("all".equals(activeMapCategory)
                    || (pp.getDisplayName().toLowerCase(Locale.ROOT).contains(activeMapCategory))) {
                extraPins.add(pp);
            }
        }
        int eIdx = 1;
        for (FullApiModels.MapPlaceItem pl : extraPins) {
            if (pl.lat == null || pl.lng == null) continue;
            Marker em = new Marker(binding.mapSchedule);
            em.setPosition(new GeoPoint(pl.lat, pl.lng));
            em.setTitle(pl.getDisplayName());
            em.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            var extraIcon = MapMarkerHelper.createSuggestionPin(this,pl.getDisplayName());
            em.setIcon(extraIcon);
            var extraPoint = new GeoPoint(pl.lat, pl.lng);
            Runnable showPlace = () -> {
                if (!locateStopAt(extraPoint)) openPlaceDetailSheet(pl, false);
            };
            em.setOnMarkerClickListener((marker, mapView) -> { showPlace.run(); return true; });
            binding.mapSchedule.getOverlays().add(em);
            nativePins.add(new GoogleMapsRenderer.Pin(extraPoint, pl.getDisplayName(), extraIcon, showPlace));
        }

        googleMaps.setPins(nativePins);
        boolean routeChanged = !routeKey.toString().equals(activeRouteKey);
        if (routeChanged) {
            activeRouteKey = routeKey.toString();
            cachedRoute = Collections.emptyList();
            if(!legOpen()){googleMaps.clearRoute();
            if (searchPins.isEmpty()) focusActiveDay();}
        } else if (cachedRoute.size() >= 2) {
            addFallbackRoute(cachedRoute);
        }
        // Notes, photo refresh, and background place responses must not reset the
        // active camera or repeatedly fetch and redraw the same route.
        int version = routeChanged ? ++routeVersion : routeVersion;
        if (routeChanged && routePts.size() >= 2) {
            FullApiModels.LatLngPoint origin = routePts.get(0);
            FullApiModels.LatLngPoint dest = routePts.get(routePts.size() - 1);
            List<FullApiModels.LatLngPoint> wp = routePts.size() > 2 ? routePts.subList(1, routePts.size() - 1) : new ArrayList<>();
            ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(origin, dest, wp, "DRIVE"))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<FullApiModels.RouteResponse> call,
                                               @NonNull Response<FullApiModels.RouteResponse> response) {
                            if (isDestroyed() || version != routeVersion) return;
                            List<GeoPoint> linePts = new ArrayList<>();
                            if (response.isSuccessful() && response.body() != null && response.body().getBestPath() != null) {
                                for (FullApiModels.LatLngPoint p : response.body().getBestPath()) {
                                    linePts.add(new GeoPoint(p.lat, p.lng));
                                }
                            }
                            if (linePts.size() < 2) {
                                Toast.makeText(ScheduleEditorActivity.this,"Không có dữ liệu tuyến đường.",Toast.LENGTH_SHORT).show();
                                return;
                            }
                            cachedRoute = linePts;
                            addFallbackRoute(linePts);
                            if(!legOpen())googleMaps.setRoute(linePts, Color.parseColor("#055E44"), 7f);
                            binding.mapSchedule.invalidate();
                        }

                        @Override
                        public void onFailure(@NonNull Call<FullApiModels.RouteResponse> call, @NonNull Throwable t) { if (version == routeVersion && !isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Không tải được tuyến đường.",Toast.LENGTH_SHORT).show(); }
                    });
        }
        binding.mapSchedule.invalidate();
    }

    private void addFallbackRoute(List<GeoPoint> points) {
        Polyline line = new Polyline();
        line.setPoints(points);
        line.getOutlinePaint().setColor(Color.parseColor("#055E44"));
        line.getOutlinePaint().setStrokeWidth(7f);
        binding.mapSchedule.getOverlays().add(line);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (googleMaps != null) googleMaps.lowMemory();
    }

    @Override
    protected void onResume() {
        if(stopAdapter!=null&&loaded)notifyStopsChanged();
        super.onResume();
        binding.mapSchedule.onResume();
        if(localDraft&&itineraryId!=null){var session=new com.greensteps.mobile.data.local.SessionManager(this);String synced=new com.greensteps.mobile.data.local.LocalTourDraftStore(this).checkoutSyncedId(itineraryId,session.getUserId());if(synced!=null&&session.isLoggedIn()){itineraryId=synced;localDraft=false;cloudAccount=myId();getIntent().putExtra("id",synced).putExtra("local_draft",false);loadDetail();}}
        if(collaborationPoller!=null)collaborationPoller.start();

    }

    @Override
    protected void onPause() {
        if(collaborationPoller!=null)collaborationPoller.stop();
        if(dragStop!=null)finishStopDrag(false);
        super.onPause();
        binding.mapSchedule.onPause();
    }

    @Override protected void onDestroy(){if(legPanel!=null)legPanel.dispose();if(collaborationPoller!=null)collaborationPoller.stop();super.onDestroy();}

    static class StopVH extends RecyclerView.ViewHolder {
        final ItemScheduleStopBinding b;
        StopVH(ItemScheduleStopBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    private class ToastCallback implements Callback<BookingModels.BasicResponse> {
        private final String okMsg;

        ToastCallback(String okMsg) {
            this.okMsg = okMsg;
        }

        @Override
        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
            Toast.makeText(ScheduleEditorActivity.this,
                    response.isSuccessful() ? okMsg : "Thao tác chưa thành công.", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
            Toast.makeText(ScheduleEditorActivity.this, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show();
        }
    }
}
