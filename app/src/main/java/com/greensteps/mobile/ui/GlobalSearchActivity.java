package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.local.SavedSearchLogic;
import com.greensteps.mobile.data.local.SavedSearchStore;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityGlobalSearchBinding;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class GlobalSearchActivity extends AppCompatActivity {

    private ActivityGlobalSearchBinding binding;
    private CatalogAdapter adapter;
    private final List<CatalogItem> results = new ArrayList<>();
    private SavedSearchStore savedSearchStore;
    private android.widget.TextView saveSearchAction,savedSearchAction,viewModeAction;
    private boolean compactMode;
    private String restoredAnchor;
    private android.app.Dialog savedSearchDialog;
    private String savedDialogScope;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGlobalSearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new CatalogAdapter((item, photo) -> {
            Motion.openDetail(this, item, photo);
        });
        compactMode=savedInstanceState!=null&&savedInstanceState.getBoolean("compact_mode");
        restoredAnchor=savedInstanceState==null?null:savedInstanceState.getString("catalog_anchor");
        adapter.setCompact(compactMode);binding.rvSearchResults.setLayoutManager(catalogLayout());
        binding.rvSearchResults.setAdapter(adapter);

        browseAll = savedInstanceState==null?getIntent().getBooleanExtra("browse_catalog",false):savedInstanceState.getBoolean("browse_all",getIntent().getBooleanExtra("browse_catalog",false));
        type = Math.max(0,Math.min(3,savedInstanceState==null?getIntent().getIntExtra("catalog_type",0):savedInstanceState.getInt("type")));
        price = Math.max(0,Math.min(3,savedInstanceState==null?getIntent().getIntExtra("catalog_price",0):savedInstanceState.getInt("price")));
        sort = Math.max(0,Math.min(3,savedInstanceState==null?getIntent().getIntExtra("catalog_sort",0):savedInstanceState.getInt("sort")));
        binding.filterType.setText(TYPES[type]);binding.filterPrice.setText(PRICES[price]);labelSort();
        if(browseAll)binding.etGlobalSearch.setHint("Tìm trong danh sách sản phẩm");
        configureSearchHeader();
        savedSearchStore=new SavedSearchStore(this);installSavedSearchActions();
        binding.filterType.setOnClickListener(v -> pick(true));
        binding.filterPrice.setOnClickListener(v -> pick(false));
        binding.filterSort.setTag("catalog_sort_action");binding.filterSort.setOnClickListener(v -> pickSort());
        binding.searchWarning.setOnClickListener(v -> performSearch(lastQuery));
        String initial = savedInstanceState == null ? getIntent().getStringExtra("query") : savedInstanceState.getString("query");
        if (browseAll || initial != null && !initial.trim().isEmpty()) {
            if(initial==null)initial="";
            binding.etGlobalSearch.setText(initial);
            binding.etGlobalSearch.setSelection(initial.length());
            performSearch(initial);
        }
        if (!browseAll && (initial == null || initial.trim().isEmpty())) {
            binding.etGlobalSearch.requestFocus();
            binding.etGlobalSearch.post(() -> androidx.core.view.WindowCompat.getInsetsController(getWindow(),binding.etGlobalSearch)
                    .show(androidx.core.view.WindowInsetsCompat.Type.ime()));
        }
        if(savedInstanceState!=null){String input=savedInstanceState.getString("input_query");if(input!=null){binding.etGlobalSearch.setText(input);binding.etGlobalSearch.setSelection(input.length());}}
        binding.etGlobalSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etGlobalSearch.getText() == null ? "" : binding.etGlobalSearch.getText().toString().trim();
                if (browseAll || !q.isEmpty()) performSearch(q);
                return true;
            }
            return false;
        });
    }

    @Override protected void onSaveInstanceState(@NonNull android.os.Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("compact_mode",compactMode);state.putString("catalog_anchor",currentAnchor());
        state.putString("query", lastQuery);state.putString("input_query",binding.etGlobalSearch.getText().toString());state.putBoolean("browse_all",browseAll);state.putInt("type",type);state.putInt("price",price);state.putInt("sort",sort);
    }

    @Override protected void onResume() {
        super.onResume();
        adapter.refreshFavorites(this);
        if(savedSearchDialog!=null&&!java.util.Objects.equals(savedDialogScope,savedSearchStore.currentScope()))savedSearchDialog.dismiss();refreshSavedSearchActions();
    }

    private LinearLayoutManager catalogLayout(){
        return compactMode?new LinearLayoutManager(this):new androidx.recyclerview.widget.GridLayoutManager(this,2);
    }
    private String currentAnchor(){
        var lm=binding.rvSearchResults.getLayoutManager();
        return lm instanceof LinearLayoutManager manager?adapter.keyAt(manager.findFirstVisibleItemPosition()):null;
    }
    private void labelViewMode(){
        if(viewModeAction==null)return;
        viewModeAction.setText(compactMode?"Th\u1ebb \u1ea3nh":"G\u1ecdn");
        viewModeAction.setContentDescription(compactMode?"Hi\u1ec3n th\u1ecb th\u1ebb \u1ea3nh, hi\u1ec7n \u0111ang d\u1ea1ng g\u1ecdn":"Hi\u1ec3n th\u1ecb d\u1ea1ng g\u1ecdn, hi\u1ec7n \u0111ang d\u1ea1ng th\u1ebb \u1ea3nh");
    }
    private void switchViewMode(){
        if(binding.rvSearchResults.isComputingLayout()){binding.rvSearchResults.post(this::switchViewMode);return;}
        String anchor=currentAnchor();
        binding.rvSearchResults.stopScroll();binding.rvSearchResults.setAdapter(null);
        compactMode=!compactMode;adapter.setCompact(compactMode);
        LinearLayoutManager layout=catalogLayout();binding.rvSearchResults.setLayoutManager(layout);
        binding.rvSearchResults.setAdapter(adapter);
        int position=adapter.positionOf(anchor);
        if(position>=0)layout.scrollToPositionWithOffset(position,0);
        labelViewMode();
    }
    private int searchVersion, type, price, sort;
    private boolean browseAll;
    private static final String[] TYPES={"Tất cả","Tour","Dịch vụ","Lưu trú"};
    private static final String[] PRICES={"Mọi mức giá","Dưới 1 triệu","1–3 triệu","Trên 3 triệu"};
    private static final String[] SORTS={"M\u1eb7c \u0111\u1ecbnh","Gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb t\u0103ng d\u1ea7n","Gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb gi\u1ea3m d\u1ea7n","\u0110\u00e1nh gi\u00e1 cao"};
    private static final String[] SORT_CHIP={"S\u1eafp x\u1ebfp","Gi\u00e1 \u2191","Gi\u00e1 \u2193","\u0110\u00e1nh gi\u00e1"};
    private int failures;
    private String lastQuery = "";

    private int searchDp(int dp){return Math.round(dp*getResources().getDisplayMetrics().density);}
    private boolean tightHeader(){
        var config=getResources().getConfiguration();
        return config.screenWidthDp<390||config.fontScale>=1.3f;
    }
    private void configureSearchHeader(){
        if(!tightHeader())return;
        var root=(android.widget.LinearLayout)binding.getRoot();
        var filters=(android.widget.LinearLayout)binding.filterType.getParent();
        int index=root.indexOfChild(filters);
        if(index<0)return;
        filters.removeView(binding.tvResultCount);
        var countParams=new android.widget.LinearLayout.LayoutParams(-1,-2);
        binding.tvResultCount.setPadding(searchDp(14),searchDp(4),searchDp(14),0);
                var countRow=new android.widget.LinearLayout(this);countRow.setId(com.greensteps.mobile.R.id.catalogCountSurface);countRow.setBackgroundResource(com.greensteps.mobile.R.drawable.gs_paper);
        countRow.addView(binding.tvResultCount,new android.widget.LinearLayout.LayoutParams(-1,-2));root.addView(countRow,index,countParams);
        for(var button:new com.google.android.material.button.MaterialButton[]{binding.filterType,binding.filterPrice,binding.filterSort}){
            var lp=new android.widget.LinearLayout.LayoutParams(0,-2,1);
            if(button!=binding.filterType)lp.setMarginStart(searchDp(3));
            button.setLayoutParams(lp);button.setMinWidth(searchDp(48));button.setMinimumWidth(searchDp(48));
            button.setSingleLine(false);button.setMaxLines(2);
        }
    }
    private void labelSort(){
        binding.filterSort.setText(SORT_CHIP[sort]);
        binding.filterSort.setContentDescription("S\u1eafp x\u1ebfp: "+SORTS[sort]);
        binding.filterPrice.setContentDescription("L\u1ecdc gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb: "+PRICES[price]);
    }
    private void pickSort(){
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("S\u1eafp x\u1ebfp (gi\u00e1 c\u00f3 th\u1ec3 kh\u00e1c \u0111\u01a1n v\u1ecb)")
            .setNegativeButton("\u0110\u00f3ng",null)
            .setSingleChoiceItems(SORTS,sort,(dialog,index)->{
                dialog.dismiss();
                if(index==sort)return;
                sort=index;labelSort();
                if(browseAll||!lastQuery.isEmpty()){
                    // A new sort deliberately starts at the first item; view-mode switches retain anchors.
                    restoredAnchor=null;
                    if(binding.pbSearch.getVisibility()!=View.VISIBLE){
                        render();binding.rvSearchResults.scrollToPosition(0);
                    }
                }
            }).show();
    }
    private android.widget.TextView savedAction(String text,String tag){
        var view=new android.widget.TextView(this);view.setText(text);view.setTag(tag);view.setTextColor(getColor(com.greensteps.mobile.R.color.gs_primary));view.setTextSize(13);view.setTypeface(view.getTypeface(),android.graphics.Typeface.BOLD);view.setGravity(android.view.Gravity.CENTER);view.setMinHeight(searchDp(48));view.setFocusable(true);view.setPadding(searchDp(6),0,searchDp(6),0);view.setBackgroundResource(com.greensteps.mobile.R.drawable.gs_paper);return view;
    }
    private void installSavedSearchActions(){
        var root=(android.widget.LinearLayout)binding.getRoot();var filters=(View)binding.filterType.getParent();int index=root.indexOfChild(filters);if(index<0)return;
        var row=new android.widget.LinearLayout(this);row.setOrientation(android.widget.LinearLayout.HORIZONTAL);row.setPadding(searchDp(14),0,searchDp(14),0);row.setId(com.greensteps.mobile.R.id.catalogSavedActionsSurface);row.setBackgroundResource(com.greensteps.mobile.R.drawable.gs_paper);
        saveSearchAction=savedAction(tightHeader()?"L\u01b0u l\u1ecdc":"L\u01b0u t\u00ecm ki\u1ebfm","save_search_action");saveSearchAction.setContentDescription("L\u01b0u t\u00ecm ki\u1ebfm");
        savedSearchAction=savedAction("T\u00ecm ki\u1ebfm \u0111\u00e3 l\u01b0u","saved_search_list_action");
        var first=new android.widget.LinearLayout.LayoutParams(0,-2,1);first.setMarginEnd(searchDp(6));row.addView(saveSearchAction,first);var second=new android.widget.LinearLayout.LayoutParams(0,-2,1);second.setMarginEnd(searchDp(6));row.addView(savedSearchAction,second);viewModeAction=savedAction("","catalog_view_mode");viewModeAction.setMinWidth(searchDp(48));row.addView(viewModeAction,new android.widget.LinearLayout.LayoutParams(-2,-2));labelViewMode();viewModeAction.setOnClickListener(v->switchViewMode());root.addView(row,index+1,new android.widget.LinearLayout.LayoutParams(-1,-2));
        saveSearchAction.setOnClickListener(v->{String scope=savedSearchStore.currentScope();if(checkSavedScope(scope))editSavedSearch(scope,null);});
        savedSearchAction.setOnClickListener(v->showSavedSearches());refreshSavedSearchActions();
    }
    private void refreshSavedSearchActions(){
        if(savedSearchStore==null||savedSearchAction==null)return;String scope=savedSearchStore.currentScope();int size=scope==null?0:savedSearchStore.list(scope).size();
        savedSearchAction.setText((tightHeader()?"\u0110\u00e3 l\u01b0u (":"T\u00ecm ki\u1ebfm \u0111\u00e3 l\u01b0u (")+size+")");savedSearchAction.setContentDescription("T\u00ecm ki\u1ebfm \u0111\u00e3 l\u01b0u ("+size+")");savedSearchAction.setEnabled(scope!=null);saveSearchAction.setEnabled(scope!=null);
    }
    private boolean checkSavedScope(String scope){
        if(scope!=null&&scope.equals(savedSearchStore.currentScope()))return true;
        if(savedSearchDialog!=null)savedSearchDialog.dismiss();refreshSavedSearchActions();android.widget.Toast.makeText(this,"Tài khoản đã thay đổi. Hãy mở lại mục tìm kiếm đã lưu.",android.widget.Toast.LENGTH_LONG).show();return false;
    }
    private void trackSavedDialog(android.app.Dialog dialog,String scope){savedSearchDialog=dialog;savedDialogScope=scope;dialog.setOnDismissListener(d->{if(savedSearchDialog==dialog){savedSearchDialog=null;savedDialogScope=null;}});}
    private String recipeSummary(SavedSearchLogic.Recipe recipe){return (recipe.query().isEmpty()?"Toàn bộ danh mục":recipe.query())+" · "+TYPES[recipe.type()]+" · "+PRICES[recipe.price()]+" · "+SORTS[recipe.sort()];}
    private void showSavedSearches(){
        String scope=savedSearchStore.currentScope();if(!checkSavedScope(scope))return;List<SavedSearchLogic.Recipe> rows=savedSearchStore.list(scope);if(!checkSavedScope(scope))return;
        var builder=new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Tìm kiếm đã lưu trên máy ("+rows.size()+"/"+SavedSearchLogic.LIMIT+")").setNegativeButton("Đóng",null);
        if(rows.isEmpty())builder.setMessage("Chưa có tìm kiếm đã lưu. Chọn Lưu tìm kiếm để đặt tên cho từ khóa và bộ lọc hiện tại. Dữ liệu chỉ lưu trên thiết bị này.");
        else{String[] labels=new String[rows.size()];for(int i=0;i<rows.size();i++)labels[i]=rows.get(i).name()+"\n"+recipeSummary(rows.get(i));builder.setItems(labels,(dialog,index)->showSavedActions(scope,rows.get(index)));}
        var dialog=builder.show();trackSavedDialog(dialog,scope);
    }
    private void showSavedActions(String scope,SavedSearchLogic.Recipe recipe){
        if(!checkSavedScope(scope))return;var current=savedSearchStore.list(scope).stream().filter(r->r.id().equals(recipe.id())).findFirst().orElse(null);
        if(current==null){android.widget.Toast.makeText(this,"Tìm kiếm này không còn trên máy.",android.widget.Toast.LENGTH_SHORT).show();refreshSavedSearchActions();return;}
        var dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle(current.name()).setItems(new String[]{"Tìm kiếm ngay","Sửa bộ lọc / đổi tên","Xóa khỏi máy"},(d,choice)->{
            if(!checkSavedScope(scope))return;if(choice==0)applySavedSearch(scope,current.id());else if(choice==1)editSavedSearch(scope,current);else confirmDeleteSearch(scope,current);
        }).setNegativeButton("Đóng",null).show();trackSavedDialog(dialog,scope);
    }
    private android.widget.EditText savedField(String hint,String value,int max,String tag){var input=new android.widget.EditText(this);input.setSingleLine(true);input.setHint(hint);input.setTag(tag);input.setText(value);input.setTextSize(15);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});return input;}
    private android.widget.Spinner savedSpinner(android.widget.LinearLayout form,String label,String[] values,int selected,String tag){
        var title=new android.widget.TextView(this);title.setText(label);title.setTextColor(getColor(com.greensteps.mobile.R.color.gs_text_secondary));title.setPadding(0,searchDp(8),0,0);form.addView(title);
        var spinner=new android.widget.Spinner(this);spinner.setTag(tag);spinner.setContentDescription(label);spinner.setMinimumHeight(searchDp(48));var adapter=new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);spinner.setSelection(selected);form.addView(spinner);return spinner;
    }
    private String savedError(SavedSearchLogic.Status status){return switch(status){case INVALID_NAME->"Nhập tên từ 1 đến 60 ký tự.";case INVALID_QUERY->"Nhập từ khóa hợp lệ (tối đa 200 ký tự).";case INVALID_FILTERS->"Kiểm tra lại bộ lọc.";case DUPLICATE_NAME->"Tên này đã được sử dụng. Hãy chọn tên khác.";case LIMIT->"Đã lưu tối đa 10 tìm kiếm. Xóa một mục trước khi lưu thêm.";case NOT_FOUND->"Tìm kiếm này không còn trên máy.";case SCOPE_CHANGED->"Tài khoản đã thay đổi. Hãy thử lại.";case STORAGE_ERROR->"Không lưu được trên máy. Vui lòng thử lại.";default->"";};}
    private void editSavedSearch(String scope,SavedSearchLogic.Recipe existing){
        if(!checkSavedScope(scope))return;if(existing==null&&savedSearchStore.list(scope).size()>=SavedSearchLogic.LIMIT){android.widget.Toast.makeText(this,savedError(SavedSearchLogic.Status.LIMIT),android.widget.Toast.LENGTH_LONG).show();return;}
        final boolean catalog=existing==null?browseAll:existing.browseAll();String query=existing==null?binding.etGlobalSearch.getText().toString().trim():existing.query();
        var form=new android.widget.LinearLayout(this);form.setOrientation(android.widget.LinearLayout.VERTICAL);form.setPadding(searchDp(22),searchDp(8),searchDp(22),searchDp(10));
        var local=new android.widget.TextView(this);local.setText("Chỉ lưu trên máy. Không chạy tìm kiếm khi lưu. Nguồn: "+(catalog?"Toàn bộ danh mục":"Tìm theo từ khóa"));local.setTextColor(getColor(com.greensteps.mobile.R.color.gs_text_secondary));form.addView(local);
        var name=savedField("Tên tìm kiếm",existing==null?"":existing.name(),SavedSearchLogic.MAX_NAME,"saved_search_name");form.addView(name);
        var keyword=savedField("Từ khóa",query,SavedSearchLogic.MAX_QUERY,"saved_search_query");form.addView(keyword);
        var t=savedSpinner(form,"Lo\u1ea1i tr\u1ea3i nghi\u1ec7m",TYPES,existing==null?type:existing.type(),"saved_search_type");var p=savedSpinner(form,"Gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb",PRICES,existing==null?price:existing.price(),"saved_search_price");var s=savedSpinner(form,"S\u1eafp x\u1ebfp",SORTS,existing==null?sort:existing.sort(),"saved_search_sort");
        var error=new android.widget.TextView(this);error.setTextColor(getColor(com.greensteps.mobile.R.color.gs_text_primary));error.setVisibility(View.GONE);form.addView(error);
        var scroll=new androidx.core.widget.NestedScrollView(this);scroll.addView(form);var dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle(existing==null?"Lưu tìm kiếm":"Sửa tìm kiếm đã lưu").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu trên máy",null).create();
        dialog.show();trackSavedDialog(dialog,scope);dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!checkSavedScope(scope))return;var draft=new SavedSearchLogic.Recipe(null,name.getText().toString(),keyword.getText().toString(),t.getSelectedItemPosition(),p.getSelectedItemPosition(),s.getSelectedItemPosition(),catalog);
            var result=savedSearchStore.save(scope,draft,existing==null?null:existing.id());if(result.status()!=SavedSearchLogic.Status.OK){error.setText(savedError(result.status()));error.setVisibility(View.VISIBLE);return;}
            dialog.dismiss();refreshSavedSearchActions();android.widget.Toast.makeText(this,"Đã lưu tìm kiếm trên máy.",android.widget.Toast.LENGTH_SHORT).show();
        });
    }
    private void confirmDeleteSearch(String scope,SavedSearchLogic.Recipe recipe){
        if(!checkSavedScope(scope))return;var dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Xóa tìm kiếm đã lưu?").setMessage("Xóa “"+recipe.name()+"” trên thiết bị này. Không ảnh hưởng các kết quả hay chuyến đi khác.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,w)->{
            if(!checkSavedScope(scope))return;var result=savedSearchStore.delete(scope,recipe.id());refreshSavedSearchActions();android.widget.Toast.makeText(this,result.status()==SavedSearchLogic.Status.OK?"Đã xóa khỏi máy.":savedError(result.status()),android.widget.Toast.LENGTH_LONG).show();
        }).show();trackSavedDialog(dialog,scope);
    }
    private void applySavedSearch(String scope,String id){
        if(!checkSavedScope(scope))return;var recipe=savedSearchStore.list(scope).stream().filter(r->r.id().equals(id)).findFirst().orElse(null);if(recipe==null||!checkSavedScope(scope))return;
        browseAll=recipe.browseAll();type=recipe.type();price=recipe.price();sort=recipe.sort();binding.filterType.setText(TYPES[type]);binding.filterPrice.setText(PRICES[price]);labelSort();
        binding.etGlobalSearch.setHint(browseAll?"Tìm trong danh sách sản phẩm":getString(com.greensteps.mobile.R.string.ui_et_global_search_hint));binding.etGlobalSearch.setText(recipe.query());binding.etGlobalSearch.setSelection(recipe.query().length());
        performSearch(recipe.query());
    }
    private void pick(boolean byType) {
        String[] options=byType?TYPES:PRICES;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(byType ? "Lo\u1ea1i tr\u1ea3i nghi\u1ec7m" : "Gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb (c\u00f3 th\u1ec3 kh\u00e1c \u0111\u01a1n v\u1ecb)")
                .setNegativeButton("Đóng",null)
                .setSingleChoiceItems(options, byType ? type : price, (d,index) -> {
                    if (byType) { type = index; binding.filterType.setText(options[index]); }
                    else { price = index; binding.filterPrice.setText(options[index]);labelSort(); }
                    d.dismiss();
                    if ((browseAll || !lastQuery.isEmpty()) && binding.pbSearch.getVisibility() != View.VISIBLE) render();
                }).show();
    }

    private void render() {
        List<CatalogItem> list = new ArrayList<>();
        for (CatalogItem it : results) {
            if (type == 1 && !it.isTour || type == 2 && it.isTour || type==3 && !it.isLodging()) continue;
            if(browseAll&&!lastQuery.trim().isEmpty()&&!EnvironmentVisuals.matches(it,lastQuery))continue;
            double cost = it.getPriceValue();
            if (!ExploreFilters.withinBudget(cost, price)) continue;
            list.add(it);
        }
        CatalogSortLogic.sort(list,sort);
        adapter.submitList(list);
        if(pending==0&&restoredAnchor!=null){int target=adapter.positionOf(restoredAnchor);restoredAnchor=null;if(target>=0&&binding.rvSearchResults.getLayoutManager() instanceof LinearLayoutManager lm)lm.scrollToPositionWithOffset(target,0);}
        binding.tvResultCount.setVisibility(View.VISIBLE);binding.tvResultCount.setText(pending>0?"Đang tải sản phẩm…":list.size()+" kết quả");
        binding.searchWarning.setVisibility(failures > 0 && pending == 0 ? View.VISIBLE : View.GONE);
        binding.searchWarning.setText(failures == 2 ? "Tìm lại" : "Chưa tải đủ kết quả. Chạm để thử lại.");
        binding.tvSearchEmpty.setVisibility(pending == 0 && list.isEmpty() ? View.VISIBLE : View.GONE);
        binding.tvSearchEmpty.setText(failures == 2 ? "Không tải được kết quả. Kiểm tra kết nối của bạn." : failures > 0 ? "Chưa có kết quả từ nguồn đã tải." : results.isEmpty()
                ? "Không có kết quả cho “" + lastQuery + "”." : "Không có kết quả theo bộ lọc này.");
    }

    private void performSearch(String q) {
        lastQuery = q;
        binding.tvResultCount.setVisibility(View.VISIBLE);binding.tvResultCount.setText("Đang tải sản phẩm…");
        failures = 0;
        binding.searchWarning.setVisibility(View.GONE);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(),binding.etGlobalSearch)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
        int version = ++searchVersion;
        adapter.submitList(null);
        results.clear();
        binding.pbSearch.setVisibility(View.VISIBLE);
        binding.tvSearchEmpty.setVisibility(View.GONE);

        cancelSearch();
        pending = 2;
        tours = browseAll?ApiClient.get(this).getTours():ApiClient.get(this).searchTours(q);
        services = browseAll?ApiClient.get(this).getServices():ApiClient.get(this).searchServices(q);
        fetch(tours, true, version);
        fetch(services, false, version);
    }

    private Call<List<CatalogItem>> tours, services;
    private int pending;

    private void fetch(Call<List<CatalogItem>> request, boolean tour, int version) {
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<List<CatalogItem>> call,
                    @NonNull Response<List<CatalogItem>> response) {
                finishSource(response.isSuccessful() ? response.body() : null);
            }
            @Override public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable t) {
                finishSource(null);
            }
            private void finishSource(List<CatalogItem> rows) {
                if (version != searchVersion || request.isCanceled() || isDestroyed() || isFinishing()) return;
                android.util.Log.i("GreenStepsCatalog","Browse "+(tour?"tours":"services")+" count="+(rows==null?-1:rows.size()));
                if (rows == null) failures++;
                else for (CatalogItem row : rows) {
                    if (row == null || row.id == null) continue;
                    row.isTour = tour;
                    results.add(row);
                }
                if (--pending == 0) {binding.pbSearch.setVisibility(View.GONE);EnvironmentVisuals.activateContext(GlobalSearchActivity.this,EnvironmentVisuals.searchTheme(GlobalSearchActivity.this,lastQuery,results));}
                render();
            }
        });
    }

    private void cancelSearch() {
        if (tours != null) tours.cancel();
        if (services != null) services.cancel();
    }

    @Override protected void onDestroy() {
        cancelSearch();if(savedSearchDialog!=null)savedSearchDialog.dismiss();
        super.onDestroy();
    }
}
