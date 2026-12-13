package com.powerpos.mobile;

import android.content.Context;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

final class ImageLoader {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private ImageLoader() { }

    static Bitmap load(String path, int reqWidth, int reqHeight) {
        if (path == null || path.length() == 0 || !new File(path).exists()) return null;
        String key = path + ":" + reqWidth + "x" + reqHeight;
        Bitmap cached = CACHE.get(key);
        if (cached != null) return cached;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / sample > reqWidth * 2 || bounds.outHeight / sample > reqHeight * 2) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bitmap = BitmapFactory.decodeFile(path, options);
        if (bitmap != null) CACHE.put(key, bitmap);
        return bitmap;
    }
}

class ProductAdapter extends BaseAdapter {
    interface Listener {
        void onAdd(Product product);
        void onOpen(Product product);
        void onEdit(Product product);
    }

    private final Context context;
    private final List<Product> products = new ArrayList<Product>();
    private final Listener listener;
    private int tier = 1;
    private final int columns;
    private final boolean canEdit;

    ProductAdapter(Context context, int columns, Listener listener, boolean canEdit) {
        this.context = context;
        this.columns = Math.max(1, columns);
        this.listener = listener;
        this.canEdit = canEdit;
    }

    void setProducts(List<Product> values) {
        products.clear();
        if (values != null) products.addAll(values);
        notifyDataSetChanged();
    }

    void setTier(int value) {
        tier = value;
        notifyDataSetChanged();
    }

    List<Product> products() { return products; }

    @Override public int getCount() { return products.size(); }
    @Override public Object getItem(int position) { return products.get(position); }
    @Override public long getItemId(int position) { return products.get(position).id; }

    @Override public View getView(int position, View convertView, ViewGroup parent) {
        Holder holder;
        if (convertView == null) {
            holder = buildHolder();
            convertView = holder.root;
            convertView.setTag(holder);
        } else {
            holder = (Holder) convertView.getTag();
        }
        Product product = products.get(position);
        holder.product = product;
        holder.description.setText(product.description);
        holder.price.setText(Totals.money(product.priceForTier(tier), "\u0E3F"));
        holder.unit.setText(product.unit == null ? "" : product.unit);
        holder.barcode.setText(product.barcode.length() == 0 ? "No barcode" : product.barcode);
        Bitmap bars = BarcodeRenderer.code128(product.barcode, 600, 100);
        if (bars != null) {
            holder.barcodeImage.setImageBitmap(bars);
            holder.barcodeImage.setVisibility(View.VISIBLE);
        } else {
            holder.barcodeImage.setImageDrawable(null);
            holder.barcodeImage.setVisibility(View.GONE);
        }
        holder.stock.setText(Totals.quantityWithUnit(product.qty, product.unit));
        holder.stock.setVisibility(View.VISIBLE);
        if (product.qty <= 0) {
            holder.stock.setTextColor(Theme.BRAND);
            holder.stock.setBackground(Theme.background(Theme.BRAND_SOFT, 8, context));
        } else if (product.qty <= product.lowStockLevel) {
            holder.stock.setTextColor(Theme.AMBER);
            holder.stock.setBackground(Theme.background(Theme.AMBER_SOFT, 8, context));
        } else {
            holder.stock.setTextColor(Theme.GREEN);
            holder.stock.setBackground(Theme.background(Theme.GREEN_SOFT, 8, context));
        }
        Bitmap bitmap = ImageLoader.load(product.imagePath, 240, 200);
        if (bitmap != null) {
            holder.image.setImageBitmap(bitmap);
            holder.image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        } else {
            holder.image.setImageDrawable(null);
            holder.image.setBackgroundColor(Color.rgb(236, 231, 222));
        }
        return convertView;
    }

    private void openInfo(Holder holder) {
        if (holder != null && holder.product != null && context instanceof Activity) {
            final Product product = holder.product;
            ProductZoomDialog.show((Activity) context, product, tier, canEdit,
                    new Runnable() {
                        @Override public void run() {
                            if (listener != null) listener.onEdit(product);
                        }
                    });
        }
    }

    private Holder buildHolder() {
        Holder h = new Holder();
        h.root = new LinearLayout(context);
        h.root.setOrientation(LinearLayout.VERTICAL);
        h.root.setBackground(Theme.background(Theme.SURFACE, 14, context));
        h.root.setElevation(Theme.dp(context, 2));
        h.root.setClipToOutline(true);
        h.root.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout imageWrap = new FrameLayout(context);
        imageWrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(context, 116)));
        h.image = new ImageView(context);
        h.image.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        h.image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        h.image.setClickable(true);
        h.imageGestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (h.product != null && listener != null) listener.onAdd(h.product);
                return true;
            }
        });
        h.image.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                h.imageGestures.onTouchEvent(event);
                return true;
            }
        });
        imageWrap.addView(h.image);

        h.stock = Theme.text(context, "", 8.5f, Theme.GREEN, true);
        h.stock.setGravity(Gravity.CENTER);
        h.stock.setPadding(Theme.dp(context, 7), Theme.dp(context, 3), Theme.dp(context, 7), Theme.dp(context, 3));
        h.stock.setBackground(Theme.background(Theme.GREEN_SOFT, 8, context));
        FrameLayout.LayoutParams stockLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stockLp.gravity = Gravity.TOP | Gravity.LEFT;
        stockLp.setMargins(Theme.dp(context, 8), Theme.dp(context, 8), 0, 0);
        imageWrap.addView(h.stock, stockLp);

        TextView add = Theme.text(context, "+", 20f, Color.WHITE, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Theme.background(Theme.BRAND, 16, context));
        FrameLayout.LayoutParams addLp = new FrameLayout.LayoutParams(Theme.dp(context, 32), Theme.dp(context, 32));
        addLp.gravity = Gravity.BOTTOM | Gravity.RIGHT;
        addLp.setMargins(0, 0, Theme.dp(context, 8), Theme.dp(context, 8));
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (h.product != null && listener != null) listener.onAdd(h.product);
            }
        });
        imageWrap.addView(add, addLp);
        imageWrap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (h.product != null && listener != null) listener.onOpen(h.product);
            }
        });
        h.root.addView(imageWrap);

        LinearLayout body = Theme.column(context);
        body.setPadding(Theme.dp(context, 9), Theme.dp(context, 7), Theme.dp(context, 9), Theme.dp(context, 9));
        h.description = Theme.text(context, "", 11f, Theme.INK, true);
        h.description.setMaxLines(2);
        h.description.setEllipsize(android.text.TextUtils.TruncateAt.END);
        h.description.setLineSpacing(Theme.dp(context, 1), 1f);
        body.addView(h.description, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(context, 42)));

        LinearLayout priceRow = Theme.row(context);
        h.price = Theme.text(context, "", 12.5f, Theme.BRAND, true);
        priceRow.addView(h.price, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.unit = Theme.text(context, "", 8.5f, Theme.MUTED, false);
        priceRow.addView(h.unit);
        body.addView(priceRow);

        h.barcodeImage = new ImageView(context);
        h.barcodeImage.setScaleType(ImageView.ScaleType.FIT_XY);
        h.barcodeImage.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams barsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(context, 28));
        barsLp.topMargin = Theme.dp(context, 4);
        body.addView(h.barcodeImage, barsLp);
        h.barcodeImage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openInfo(h); }
        });
        h.barcode = Theme.text(context, "", 7.5f, Theme.MUTED, false);
        h.barcode.setGravity(Gravity.CENTER);
        h.barcode.setSingleLine(true);
        h.barcode.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        h.barcode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openInfo(h); }
        });
        LinearLayout.LayoutParams barcodeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barcodeLp.topMargin = Theme.dp(context, 1);
        body.addView(h.barcode, barcodeLp);
        h.root.addView(body);
        return h;
    }

    private static final class Holder {
        LinearLayout root;
        ImageView image;
        GestureDetector imageGestures;
        TextView description;
        TextView price;
        TextView unit;
        TextView barcode;
        ImageView barcodeImage;
        TextView stock;
        Product product;
    }
}

