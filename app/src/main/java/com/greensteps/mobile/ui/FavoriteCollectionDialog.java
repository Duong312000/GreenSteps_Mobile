package com.greensteps.mobile.ui;

import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.data.local.FavoriteCollectionStore;
import com.greensteps.mobile.data.model.CustomerModels.FavoriteItem;
import com.greensteps.mobile.data.model.FavoriteComparison;
import com.greensteps.mobile.domain.FavoriteCollections;
import com.greensteps.mobile.domain.FavoriteCollections.Book;
import com.greensteps.mobile.domain.FavoriteCollections.Collection;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** No online calls: current loaded favorites are only referenced. */
final class FavoriteCollectionDialog {
    private final FavoritesActivity activity;
    private final FavoriteCollectionStore store;
    private final BooleanSupplier current;
    private final Consumer<String> filter;
    private final List<FavoriteItem> favorites;
    private final Set<String> available=new LinkedHashSet<>();
    private AlertDialog dialog;
    private boolean closed;
    FavoriteCollectionDialog(FavoritesActivity a,FavoriteCollectionStore store,List<FavoriteItem> rows,BooleanSupplier current,Consumer<String> filter){
        activity=a;this.store=store;this.current=current;this.filter=filter;
        favorites=new ArrayList<>();for(FavoriteItem f:FavoriteComparison.selectable(rows)){String ref=FavoriteComparison.key(f);if(FavoriteCollections.validRef(ref)){favorites.add(f);available.add(ref);}}
    }
    boolean valid(){return !closed&&!activity.isDestroyed()&&!activity.isFinishing()&&current.getAsBoolean();}
    void close(){closed=true;if(dialog!=null)dialog.dismiss();}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout p=new LinearLayout(activity);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(16),dp(6),dp(16),dp(10));return p;}
    private void text(LinearLayout p,String s,boolean strong){TextView v=new TextView(activity);v.setText(s);v.setTextSize(strong?16:13);if(strong)v.setTypeface(v.getTypeface(),android.graphics.Typeface.BOLD);v.setPadding(0,dp(6),0,dp(5));p.addView(v);}
    private void button(LinearLayout p,String s,Runnable run){MaterialButton b=new MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->{if(valid())run.run();});p.addView(b,new LinearLayout.LayoutParams(-1,-2));}
    private ScrollView wrap(LinearLayout p){ScrollView s=new ScrollView(activity);s.addView(p);return s;}
    private void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_LONG).show();}
    private void replace(AlertDialog d){if(dialog!=null)dialog.dismiss();dialog=d;d.show();}
    void show(){
        if(!valid())return;Book book;
        try{book=store.read();}catch(RuntimeException e){toast(e.getMessage());return;}
        LinearLayout p=col();text(p,"Chỉ tổ chức các mục đã yêu thích trên máy này. Không ảnh hưởng danh sách yêu thích và không đồng bộ bộ sưu tập.",false);
        button(p,"Tất cả yêu thích ("+favorites.size()+")",()->select(null));
        button(p,"+ Tạo bộ sưu tập",()->name(null));
        for(Collection collection:book.collections){
            int unavailable=book.unavailable(collection.id,available);
            text(p,collection.name,true);text(p,(collection.refs.size()-unavailable)+" mục hiện có"+(unavailable>0?" • "+unavailable+" mục không còn trong danh sách":""),false);
            LinearLayout actions=new LinearLayout(activity);actions.setOrientation(LinearLayout.HORIZONTAL);
            MaterialButton open=new MaterialButton(activity);open.setText("Xem");open.setAllCaps(false);open.setOnClickListener(v->select(collection.id));actions.addView(open,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton manage=new MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);manage.setText("Quản lý");manage.setAllCaps(false);manage.setOnClickListener(v->manage(collection.id));actions.addView(manage,new LinearLayout.LayoutParams(0,-2,1));p.addView(actions);
        }
        if(book.collections.isEmpty())text(p,"Chưa có bộ sưu tập. Ví dụ: Đà Lạt cuối tuần, Tour gia đình.",false);
        replace(new MaterialAlertDialogBuilder(activity).setTitle("Bộ sưu tập").setView(wrap(p)).setNegativeButton("Đóng",null).create());
    }
    private void select(String id){if(!valid())return;if(dialog!=null)dialog.dismiss();filter.accept(id);}
    private void manage(String id){
        if(!valid())return;
        Collection c=store.read().find(id);if(c==null){show();return;}
        LinearLayout p=col();text(p,c.name,true);
        button(p,"Chọn mục trong bộ sưu tập",()->membership(id));
        button(p,"Đổi tên",()->name(c));
        button(p,"Xóa bộ sưu tập",()->{
            AlertDialog d=new MaterialAlertDialogBuilder(activity).setTitle("Xóa bộ sưu tập?")
                    .setMessage("Chỉ xóa nhóm "+c.name+". Mọi mục yêu thích vẫn được giữ nguyên.")
                    .setNegativeButton("Hủy",(x,w)->manage(id)).setPositiveButton("Xóa nhóm",(x,w)->{
                        try{if(!valid())return;store.update(b->b.delete(id));filter.accept(null);show();}catch(RuntimeException ex){toast(ex.getMessage());manage(id);}
                    }).create();replace(d);
        });
        replace(new MaterialAlertDialogBuilder(activity).setTitle("Quản lý bộ sưu tập").setView(p).setNegativeButton("Quay lại",(d,w)->show()).create());
    }
    private void name(Collection old){
        if(!valid())return;
        LinearLayout p=col();EditText edit=new EditText(activity);edit.setHint("Tên bộ sưu tập");edit.setSingleLine(true);edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);edit.setText(old==null?"":old.name);p.addView(edit);
        AlertDialog d=new MaterialAlertDialogBuilder(activity).setTitle(old==null?"Tạo bộ sưu tập":"Đổi tên bộ sưu tập").setView(p).setNegativeButton("Hủy",(x,w)->show()).setPositiveButton("Lưu",null).create();
        replace(d);d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{if(!valid())return;String name=edit.getText().toString();String id=old==null?UUID.randomUUID().toString():old.id;
                store.update(b->{if(old==null)b.create(id,name);else b.rename(id,name);});filter.accept(id);
                if(old==null)membership(id);else manage(id);
            }catch(RuntimeException e){edit.setError(e.getMessage());}
        });
    }
    private void membership(String id){
        if(!valid())return;
        Collection c=store.read().find(id);if(c==null){show();return;}
        List<String> old=com.greensteps.mobile.util.CompatCollections.immutableList(c.refs);LinearLayout p=col();
        int missing=0;for(String ref:old)if(!available.contains(ref))missing++;
        final CheckBox removeMissing=new CheckBox(activity);removeMissing.setText("Bỏ "+missing+" liên kết không còn trong danh sách");if(missing>0){text(p,missing+" mục không hiện trong danh sách hiện tại. Mặc định giữ liên kết để tránh mất dữ liệu khi tải thiếu.",false);p.addView(removeMissing);}
        text(p,"Chọn hoặc bỏ chọn các mục đang có trong danh sách yêu thích.",false);
        List<CheckBox> choices=new ArrayList<>();for(FavoriteItem f:favorites){CheckBox box=new CheckBox(activity);box.setText(f.getDisplayTitle()+(f.destination==null||com.greensteps.mobile.util.CompatText.isBlank(f.destination)?"":" • "+f.destination));box.setChecked(old.contains(FavoriteComparison.key(f)));p.addView(box);choices.add(box);}
        if(choices.isEmpty())text(p,"Chưa có mục yêu thích để thêm.",false);
        AlertDialog d=new MaterialAlertDialogBuilder(activity).setTitle("Chọn mục · "+c.name).setView(wrap(p)).setNegativeButton("Hủy",(x,w)->manage(id)).setPositiveButton("Lưu",null).create();
        replace(d);d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{if(!valid())return;Set<String> picked=new LinkedHashSet<>();for(int i=0;i<choices.size();i++)if(choices.get(i).isChecked())picked.add(FavoriteComparison.key(favorites.get(i)));
                store.update(b->{Collection latest=b.find(id);if(latest==null||!latest.refs.equals(old))throw new IllegalStateException("Bộ sưu tập đã thay đổi. Mở lại trước khi sửa.");b.assign(id,available,picked,removeMissing.isChecked());});filter.accept(id);manage(id);
            }catch(RuntimeException e){toast(e.getMessage());}
        });
    }
}