package com.example.torch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final String ALIBABA_APP = "com.alibaba.intl.android.apps.poseidon";

    private final String[] categories = {
        "چادر و سرپناه", "کیسه خواب و زیرانداز", "کوله‌پشتی", "پخت‌وپز و اجاق",
        "ظروف و قمقمه", "روشنایی و چراغ", "لباس و کفش کوهنوردی", "ابزار و چاقو",
        "مبلمان کمپ", "ایمنی و کمک‌های اولیه"
    };
    private final String[] searchWords = {
        "camping tent", "sleeping bag", "camping backpack", "camping stove",
        "camping cookware", "camping lantern", "hiking clothing", "camping multitool",
        "camping chair table", "outdoor survival kit"
    };
    private final int[] prices = {1, 2, 3, 5, 8, 10, 15, 20, 30, 50};
    private final String[] orderLabels = {"فقط ۱ عدد", "تا ۲ عدد", "تا ۳ عدد", "تا ۵ عدد"};
    private final int[] orderValues = {1, 2, 3, 5};
    private final String[] markets = {
        "در بازار ایران وجود ندارد", "کمیاب است", "کارایی و قیمت کاملاً برتر"
    };

    private Bitmap blurred;
    private Spinner categorySpinner, priceSpinner, orderSpinner, marketSpinner;
    private GlassLayout filters, popup;
    private FrameLayout stage;
    private View drop;
    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bitmap photo = BitmapFactory.decodeResource(getResources(), R.drawable.forest_bg);
        Bitmap small = Bitmap.createScaledBitmap(photo, Math.max(1, photo.getWidth() / 24),
            Math.max(1, photo.getHeight() / 24), true);
        blurred = Bitmap.createScaledBitmap(small, photo.getWidth() / 2, photo.getHeight() / 2, true);

        FrameLayout root = new FrameLayout(this);
        ImageView background = new ImageView(this);
        background.setImageBitmap(photo);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        column.setPadding(dp(14), dp(34), dp(14), dp(18));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        TextView title = text("جستجوگر تجهیزات کمپینگ", 22);
        title.setGravity(Gravity.CENTER);
        column.addView(title);

        filters = new GlassLayout(this);
        String[] priceLabels = new String[prices.length];
        for (int i = 0; i < prices.length; i++) {
            priceLabels[i] = "تا " + prices[i] + " دلار";
        }
        categorySpinner = addSpinner(filters, "دسته‌بندی", categories);
        priceSpinner = addSpinner(filters, "حداکثر قیمت یک عدد", priceLabels);
        orderSpinner = addSpinner(filters, "حداقل سفارش", orderLabels);
        marketSpinner = addSpinner(filters, "وضعیت بازار ایران", markets);
        priceSpinner.setSelection(5);
        column.addView(filters, spaced(-2, 0));

        stage = new FrameLayout(this);
        column.addView(stage, spaced(0, 1));
        buildPopup();

        TextView search = glassButton("جستجو", new Runnable() {
            @Override
            public void run() {
                search();
            }
        });
        search.setTextSize(20f);
        column.addView(search, new LinearLayout.LayoutParams(-1, dp(56)));

        setContentView(root);
    }

    private void buildPopup() {
        popup = new GlassLayout(this);
        popup.setVisibility(View.INVISIBLE);

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !url.startsWith("https://") && !url.startsWith("http://");
            }
        });
        popup.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout row = new LinearLayout(this);
        addToRow(row, glassButton("مشاهده صفحه محصول", new Runnable() {
            @Override
            public void run() {
                openProduct();
            }
        }));
        addToRow(row, glassButton("بازار ایران", new Runnable() {
            @Override
            public void run() {
                checkIran();
            }
        }));
        popup.addView(row);

        LinearLayout row2 = new LinearLayout(this);
        addToRow(row2, glassButton("ارزیابی", new Runnable() {
            @Override
            public void run() {
                evaluate();
            }
        }));
        addToRow(row2, glassButton("بزرگ / کوچک", new Runnable() {
            @Override
            public void run() {
                filters.setVisibility(filters.getVisibility() == View.GONE ? View.VISIBLE : View.GONE);
            }
        }));
        addToRow(row2, glassButton("بستن", new Runnable() {
            @Override
            public void run() {
                closePopup();
            }
        }));
        popup.addView(row2);
        stage.addView(popup, new FrameLayout.LayoutParams(-1, -1));

        drop = new View(this);
        GradientDrawable water = new GradientDrawable();
        water.setShape(GradientDrawable.OVAL);
        water.setColor(0xAAD8F4FF);
        water.setStroke(dp(1), 0xFFFFFFFF);
        drop.setBackground(water);
        drop.setVisibility(View.GONE);
        stage.addView(drop, new FrameLayout.LayoutParams(dp(26), dp(34), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    }

    private void search() {
        int i = categorySpinner.getSelectedItemPosition();
        String words = "premium multifunctional " + searchWords[i];
        web.loadUrl("https://www.alibaba.com/trade/search?SearchText=" + Uri.encode(words)
            + "&pricet=" + prices[priceSpinner.getSelectedItemPosition()]
            + "&moqt=" + orderValues[orderSpinner.getSelectedItemPosition()]);
        pourPopup();
    }

    private void pourPopup() {
        popup.setVisibility(View.INVISIBLE);
        drop.setVisibility(View.VISIBLE);
        drop.setTranslationY(-dp(260));
        drop.animate().translationY(0).setDuration(380)
            .setInterpolator(new AccelerateInterpolator())
            .withEndAction(new Runnable() {
                @Override
                public void run() {
                    drop.setVisibility(View.GONE);
                    popup.setVisibility(View.VISIBLE);
                    popup.setPivotX(popup.getWidth() / 2f);
                    popup.setPivotY(0);
                    popup.setScaleX(0.08f);
                    popup.setScaleY(0.05f);
                    popup.animate().scaleX(1).scaleY(1).setDuration(620)
                        .setInterpolator(new OvershootInterpolator(1.4f)).start();
                }
            }).start();
    }

    private void closePopup() {
        popup.setVisibility(View.INVISIBLE);
        filters.setVisibility(View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (popup.getVisibility() == View.VISIBLE) {
            if (web.canGoBack()) {
                web.goBack();
            } else {
                closePopup();
            }
        } else {
            super.onBackPressed();
        }
    }

    private void openProduct() {
        String url = web.getUrl();
        if (url == null || !url.contains("/product-detail/")) {
            toast("اول در پنجره روی یک محصول بزن");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        try {
            startActivity(new Intent(intent).setPackage(ALIBABA_APP));
        } catch (ActivityNotFoundException e) {
            open(url);
        }
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("مرورگری پیدا نشد");
        }
    }

    private void checkIran() {
        final EditText name = new EditText(this);
        name.setText(categories[categorySpinner.getSelectedItemPosition()]);
        final String[] sites = {"ترب", "دیجی‌کالا", "گوگل"};
        final String[] urls = {
            "https://torob.com/search/?query=",
            "https://www.digikala.com/search/?q=",
            "https://www.google.com/search?q="
        };
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        box.addView(name);
        for (int i = 0; i < sites.length; i++) {
            final String base = urls[i];
            TextView link = new TextView(this);
            link.setText("جستجو در " + sites[i]);
            link.setTextSize(18f);
            link.setPadding(0, dp(14), 0, dp(14));
            link.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    open(base + Uri.encode(name.getText().toString()));
                }
            });
            box.addView(link);
        }
        new AlertDialog.Builder(this).setTitle("اسم محصول را دقیق کن")
            .setView(box).setNegativeButton("بستن", null).show();
    }

    private void evaluate() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        final EditText years = field(box, "سابقه Gold Supplier (سال)");
        final EditText price = field(box, "قیمت یک عدد (دلار)");
        final EditText moq = field(box, "حداقل سفارش");
        final EditText side = field(box, "بزرگ‌ترین ضلع کارتن (سانتی‌متر)");
        final EditText weight = field(box, "وزن ارسالی (کیلوگرم)");
        final CheckBox verified = check(box, "تأییدیه معتبر دارد");
        final CheckBox quality = check(box, "کیفیت بالا، نوآور و ترند");
        final CheckBox color = check(box, "رنگ چشمگیر و مدرن");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        new AlertDialog.Builder(this).setTitle("ارزیابی محصول").setView(scroll)
            .setNegativeButton("انصراف", null)
            .setPositiveButton("بررسی", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    showVerdict(number(years), number(price), number(moq), number(side),
                        number(weight), verified.isChecked(), quality.isChecked(), color.isChecked());
                }
            }).show();
    }

    private void showVerdict(double years, double price, double moq, double side,
            double weight, boolean verified, boolean quality, boolean color) {
        if (years < 0 || price < 0 || moq < 0 || side < 0 || weight < 0) {
            toast("همه عددها را وارد کن");
            return;
        }
        StringBuilder fails = new StringBuilder();
        if (years <= 3) fails.append("• سابقه باید بالای ۳ سال باشد\n");
        if (!verified) fails.append("• تأییدیه معتبر ندارد\n");
        if (price > prices[priceSpinner.getSelectedItemPosition()]) fails.append("• قیمت بالاتر از سقف است\n");
        if (moq > orderValues[orderSpinner.getSelectedItemPosition()]) fails.append("• حداقل سفارش زیاد است\n");
        if (side >= 50) fails.append("• کارتن باید زیر ۵۰ سانتی‌متر باشد\n");
        if (weight >= 20) fails.append("• وزن باید زیر ۲۰ کیلو باشد\n");
        if (!quality) fails.append("• کیفیت / نوآوری کافی نیست\n");
        if (!color) fails.append("• رنگ جذاب نیست\n");

        String result;
        if (fails.length() > 0) {
            result = "رد شد:\n" + fails;
        } else {
            result = "قبول شد\n"
                + (side < 30 ? "ابعاد: اولویت اول\n" : "ابعاد: قابل قبول\n")
                + (weight < 5 ? "وزن: اولویت اول\n" : "وزن: قابل قبول\n")
                + "بازار ایران: " + markets[marketSpinner.getSelectedItemPosition()];
        }
        new AlertDialog.Builder(this).setTitle("نتیجه").setMessage(result)
            .setPositiveButton("باشه", null).show();
    }

    private double number(EditText field) {
        StringBuilder out = new StringBuilder();
        for (char c : field.getText().toString().toCharArray()) {
            if (Character.isDigit(c)) out.append(Character.digit(c, 10));
            else if (c == '.' || c == '٫' || c == '/') out.append('.');
        }
        try {
            return Double.parseDouble(out.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private EditText field(LinearLayout parent, String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        parent.addView(edit);
        return edit;
    }

    private CheckBox check(LinearLayout parent, String label) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        parent.addView(box);
        return box;
    }

    /** Text with a fixed shadow, so it looks lifted off the background. */
    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(0xFFFFFFFF);
        view.setShadowLayer(dp(3), dp(2), dp(4), 0xCC000000);
        view.setPadding(dp(4), dp(2), dp(4), dp(6));
        return view;
    }

    private TextView glassButton(String label, final Runnable action) {
        TextView button = text(label, 14);
        button.setGravity(Gravity.CENTER);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] {0x99FFFFFF, 0x33FFFFFF, 0x55BFE9FF});
        glass.setCornerRadius(dp(28));
        glass.setStroke(dp(1), 0xCCFFFFFF);
        button.setBackground(glass);
        button.setElevation(dp(6));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return button;
    }

    private Spinner addSpinner(LinearLayout parent, String label, final String[] items) {
        parent.addView(text(label, 13));
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup group) {
                TextView view = (TextView) super.getView(position, convertView, group);
                view.setTextColor(0xFFFFFFFF);
                view.setShadowLayer(dp(2), dp(1), dp(3), 0xCC000000);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup group) {
                TextView view = (TextView) super.getDropDownView(position, convertView, group);
                view.setTextColor(0xFFFFFFFF);
                view.setPadding(dp(16), dp(14), dp(16), dp(14));
                return view;
            }
        });
        GradientDrawable field = new GradientDrawable();
        field.setColor(0x33FFFFFF);
        field.setCornerRadius(dp(16));
        field.setStroke(dp(1), 0x99FFFFFF);
        spinner.setBackground(field);
        GradientDrawable list = new GradientDrawable();
        list.setColor(0xE6203038);
        list.setCornerRadius(dp(18));
        list.setStroke(dp(1), 0x99FFFFFF);
        spinner.setPopupBackgroundDrawable(list);
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(40)));
        return spinner;
    }

    private LinearLayout.LayoutParams spaced(int height, float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height, weight);
        params.setMargins(0, dp(6), 0, dp(10));
        return params;
    }

    private void addToRow(LinearLayout row, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(42), 1);
        params.setMargins(dp(3), dp(6), dp(3), 0);
        row.addView(view, params);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Frosted "liquid glass" panel: blurred background, light tint and a bright rim. */
    private class GlassLayout extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final RectF bounds = new RectF();
        private final int[] location = new int[2];

        GlassLayout(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(12), dp(10), dp(12), dp(12));
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            View root = getRootView();
            float scale = Math.max((float) root.getWidth() / blurred.getWidth(),
                (float) root.getHeight() / blurred.getHeight());
            getLocationInWindow(location);
            matrix.setScale(scale, scale);
            matrix.postTranslate((root.getWidth() - blurred.getWidth() * scale) / 2 - location[0],
                (root.getHeight() - blurred.getHeight() * scale) / 2 - location[1]);
            BitmapShader shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(matrix);
            bounds.set(dp(1), dp(1), getWidth() - dp(1), getHeight() - dp(1));
            float radius = dp(28);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(shader);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                new int[] {0x66FFFFFF, 0x14FFFFFF, 0x40000000}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(0xB3FFFFFF);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setColor(0xFF000000);
        }
    }
}
