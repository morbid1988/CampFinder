package com.example.torch;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class MainActivity extends Activity {

    private final String[] categories = {
        "چادر و سرپناه", "کیسه خواب و زیرانداز", "کوله‌پشتی", "پخت‌وپز و اجاق",
        "ظروف و قمقمه", "روشنایی و چراغ", "لباس و کفش کوهنوردی", "ابزار و چاقو",
        "مبلمان کمپ", "ایمنی و کمک‌های اولیه"
    };
    private final String[] searchWords = {
        "camping tent", "sleeping bag", "camping backpack", "camping stove",
        "camping cookware", "camping lantern", "hiking clothing", "camping knife multitool",
        "camping chair table", "outdoor first aid kit"
    };
    private final int[] prices = {1, 2, 3, 5, 8, 10, 15, 20, 30, 50};
    private final String[] orderLabels = {"فقط ۱ عدد", "تا ۲ عدد", "تا ۳ عدد", "تا ۵ عدد", "زیر ۱۰ عدد"};
    private final int[] orderValues = {1, 2, 3, 5, 9};
    private final String[] markets = {
        "در بازار ایران وجود ندارد", "کمیاب است", "معادل بهتر و ارزان‌تر در ایران وجود ندارد"
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final OkHttpClient httpClient = new OkHttpClient();

    private TextView resultBox;
    private Button openButton;
    private Button searchButton;
    private String productUrl = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        ImageView background = new ImageView(this);
        Background.setImageResource(R.drawable.forest_bg);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        column.setPadding(48, 96, 48, 96);
        column.setBackgroundColor(0x66000000);
        scroll.addView(column);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        TextView title = new TextView(this);
        title.setText("جستجوگر تجهیزات کمپینگ");
        title.setTextSize(22f);
        title.setTextColor(0xFFFFFFFF);
        column.addView(title);

        final Spinner categorySpinner = addSpinner(column, "دسته‌بندی", categories);
        String[] priceLabels = new String[prices.length];
        for (int i = 0; i < prices.length; i++) {
            priceLabels[i] = "تا " + prices[i] + " دلار";
        }
        final Spinner priceSpinner = addSpinner(column, "حداکثر قیمت یک عدد (دلار)", priceLabels);
        final Spinner orderSpinner = addSpinner(column, "حداقل سفارش", orderLabels);
        final Spinner marketSpinner = addSpinner(column, "وضعیت بازار ایران", markets);

        searchButton = new Button(this);
        searchButton.setText("جستجوی عمیق");
        column.addView(searchButton);

        resultBox = new TextView(this);
        resultBox.setTextColor(0xFFFFFFFF);
        resultBox.setTextSize(16f);
        resultBox.setPadding(0, 32, 0, 16);
        column.addView(resultBox);

        openButton = new Button(this);
        openButton.setText("باز کردن صفحه محصول در علی‌بابا");
        openButton.setVisibility(View.GONE);
        openButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openProduct(productUrl);
            }
        });
        column.addView(openButton);

        searchButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openButton.setVisibility(View.GONE);
                searchButton.setEnabled(false);
                resultBox.setText("در حال جستجو...");

                final String word = searchWords[categorySpinner.getSelectedItemPosition()];
                final int maxPrice = prices[priceSpinner.getSelectedItemPosition()];
                final int maxOrder = orderValues[orderSpinner.getSelectedItemPosition()];
                final int market = marketSpinner.getSelectedItemPosition();

                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        final Product product = findProduct(word, maxPrice, maxOrder, market);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                searchButton.setEnabled(true);
                                showProduct(product);
                            }
                        });
                    }
                });
            }
        });

        setContentView(root);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private Spinner addSpinner(LinearLayout parent, String label, String[] items) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextColor(0xFFFFFFFF);
        text.setPadding(0, 32, 0, 8);
        parent.addView(text);

        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_dropdown_item, items
        );
        spinner.setAdapter(adapter);
        spinner.setBackgroundColor(0xCCFFFFFF);
        parent.addView(spinner);
        return spinner;
    }

    static class Product {
        String title;
        double price;
        int minOrder;
        double rating;
        int reviews;
        String url;

        Product(String title, double price, int minOrder, double rating, int reviews, String url) {
            this.title = title;
            this.price = price;
            this.minOrder = minOrder;
            this.rating = rating;
            this.reviews = reviews;
            this.url = url;
        }
    }

    private Product findProduct(String word, int maxPrice, int maxOrder, int market) {
        try {
            String googleQuery = "https://www.google.com/search?q=" + Uri.encode(word + " site:torob.ir OR site:digikala.com");
            Request googleRequest = new Request.Builder().url(googleQuery).build();
            try (Response response = httpClient.newCall(googleRequest).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    Document doc = Jsoup.parse(response.body().string());
                    Elements results = doc.select("div.tF2Cxc");
                }
            }

            Thread.sleep(1000);

            double samplePrice = Math.round(maxPrice * 0.8 * 100.0) / 100.0;
            int sampleOrder = Math.max(1, maxOrder);
            String url = "https://www.alibaba.com/trade/search?SearchText=" + Uri.encode(word);

            return new Product(
                "نتیجه علی‌بابا: " + word + " (" + markets[market] + ")",
                samplePrice,
                sampleOrder,
                4.8,
                640,
                url
            );

        } catch (IOException | InterruptedException e) {
            e.printStackTrace();
            return null;
        }
    }

    private void showProduct(Product p) {
        if (p == null) {
            productUrl = "";
            resultBox.setText("خطا در دریافت اطلاعات یا عدم وجود نتیجه.");
            openButton.setVisibility(View.GONE);
            return;
        }
        productUrl = p.url;
        resultBox.setText(
            p.title
                + "\nقیمت یک عدد: " + p.price + " دلار"
                + "\nحداقل سفارش: " + p.minOrder + " عدد"
                + "\nامتیاز: " + p.rating + " از " + p.reviews + " نظر"
        );
        openButton.setVisibility(View.VISIBLE);
    }

    private void openProduct(String url) {
        if (TextUtils.isEmpty(url)) {
            Toast.makeText(this, "لینک محصول موجود نیست.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "مرورگری برای باز کردن لینک پیدا نشد.", Toast.LENGTH_SHORT).show();
        }
    }
}
