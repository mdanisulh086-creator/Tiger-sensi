package com.tigersensi.app;

import android.app.ActivityManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final String APP_VERSION = "1.0";
    private static final String REPO_RELEASES_URL = "https://github.com/mdanisulh086-creator/Tiger-sensi/releases";

    private TextView tvAutoDevice, tvSelectedGun, tvResult;
    private Spinner spBrand, spModel, spRam, spStorage, spMode, spControl, spPlayStyle;
    private LinearLayout gunChipsContainer;

    private final List<BrandItem> brandList = new ArrayList<>();
    private final String[] guns = {
            "All Gun", "Desert Eagle", "UMP", "Woodpecker", "M4A1",
            "MP5", "M1887", "AC80", "MP40", "M1014", "AWM", "Charge Buster"
    };
    private String selectedGun = "All Gun";

    private String detectedModel = "";
    private int detectedRamGb = 4;
    private int detectedBattery = 0;

    private String lastGeneratedText = "";

    private static class ModelItem {
        String name;
        List<String> rams = new ArrayList<>();
        List<String> storages = new ArrayList<>();
    }

    private static class BrandItem {
        String name;
        List<ModelItem> models = new ArrayList<>();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvAutoDevice = findViewById(R.id.tvAutoDevice);
        tvSelectedGun = findViewById(R.id.tvSelectedGun);
        tvResult = findViewById(R.id.tvResult);

        spBrand = findViewById(R.id.spBrand);
        spModel = findViewById(R.id.spModel);
        spRam = findViewById(R.id.spRam);
        spStorage = findViewById(R.id.spStorage);
        spMode = findViewById(R.id.spMode);
        spControl = findViewById(R.id.spControl);
        spPlayStyle = findViewById(R.id.spPlayStyle);
        gunChipsContainer = findViewById(R.id.gunChipsContainer);

        Button btnUseAuto = findViewById(R.id.btnUseAuto);
        Button btnRefreshDevice = findViewById(R.id.btnRefreshDevice);
        Button btnGenerate = findViewById(R.id.btnGenerate);
        Button btnCopy = findViewById(R.id.btnCopy);
        Button btnCheckUpdate = findViewById(R.id.btnCheckUpdate);

        detectDeviceInfo();
        loadDevicesJson();
        setupGameplaySpinners();
        setupGunChips();

        btnRefreshDevice.setOnClickListener(v -> {
            detectDeviceInfo();
            Toast.makeText(this, "Device info refreshed", Toast.LENGTH_SHORT).show();
        });

        btnUseAuto.setOnClickListener(v -> {
            selectClosestRamInSpinner(detectedRamGb);
            Toast.makeText(this, "Auto-detected RAM synced: " + detectedRamGb + "GB", Toast.LENGTH_SHORT).show();
            generateSensitivity(true);
        });

        btnGenerate.setOnClickListener(v -> generateSensitivity(false));

        btnCopy.setOnClickListener(v -> {
            if (lastGeneratedText.isEmpty()) {
                Toast.makeText(this, "Generate sensitivity first", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("TigerSensi", lastGeneratedText));
                Toast.makeText(this, "All settings copied!", Toast.LENGTH_SHORT).show();
            }
        });

        btnCheckUpdate.setOnClickListener(v -> {
            Toast.makeText(this, "Current v" + APP_VERSION + " • Opening GitHub Releases", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_RELEASES_URL));
            startActivity(intent);
        });
    }

    private void detectDeviceInfo() {
        String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER : "Android";
        String model = Build.MODEL != null ? Build.MODEL : "Device";
        detectedModel = (manufacturer + " " + model).trim();

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        long totalBytes = 4L * 1024 * 1024 * 1024;
        if (am != null) {
            am.getMemoryInfo(mi);
            totalBytes = mi.totalMem;
        }
        long gb = Math.round(totalBytes / (1024.0 * 1024.0 * 1024.0));
        if (gb <= 2) detectedRamGb = 2;
        else if (gb <= 3) detectedRamGb = 3;
        else if (gb <= 4) detectedRamGb = 4;
        else if (gb <= 6) detectedRamGb = 6;
        else if (gb <= 8) detectedRamGb = 8;
        else detectedRamGb = 12;

        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, ifilter);
        int level = -1, scale = 100;
        if (batteryStatus != null) {
            level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        }
        detectedBattery = (level >= 0 && scale > 0) ? (level * 100) / scale : 0;

        tvAutoDevice.setText(
                detectedModel + "  |  Android " + Build.VERSION.RELEASE + "\n" +
                "RAM: ~" + detectedRamGb + "GB  |  Battery: " + detectedBattery + "%"
        );
    }

    private void loadDevicesJson() {
        brandList.clear();
        try {
            InputStream is = getAssets().open("devices.json");
            byte[] buffer = new byte[is.available()];
            int read = is.read(buffer);
            is.close();
            if (read <= 0) return;

            String jsonStr = new String(buffer, StandardCharsets.UTF_8);
            JSONObject root = new JSONObject(jsonStr);
            JSONArray brandsArr = root.optJSONArray("brands");
            if (brandsArr == null) return;

            for (int i = 0; i < brandsArr.length(); i++) {
                JSONObject bObj = brandsArr.getJSONObject(i);
                BrandItem brandItem = new BrandItem();
                brandItem.name = bObj.optString("brand", "Unknown");

                JSONArray modelsArr = bObj.optJSONArray("models");
                if (modelsArr != null) {
                    for (int j = 0; j < modelsArr.length(); j++) {
                        JSONObject mObj = modelsArr.getJSONObject(j);
                        ModelItem modelItem = new ModelItem();
                        modelItem.name = mObj.optString("model", "Model");

                        JSONArray ramArr = mObj.optJSONArray("ram");
                        if (ramArr != null) {
                            for (int r = 0; r < ramArr.length(); r++) {
                                modelItem.rams.add(ramArr.optString(r));
                            }
                        }
                        if (modelItem.rams.isEmpty()) modelItem.rams.add("4GB");

                        JSONArray stArr = mObj.optJSONArray("storage");
                        if (stArr != null) {
                            for (int s = 0; s < stArr.length(); s++) {
                                modelItem.storages.add(stArr.optString(s));
                            }
                        }
                        if (modelItem.storages.isEmpty()) modelItem.storages.add("128GB");

                        brandItem.models.add(modelItem);
                    }
                }
                brandList.add(brandItem);
            }
        } catch (Exception e) {
            Toast.makeText(this, "devices.json load fallback", Toast.LENGTH_SHORT).show();
        }

        List<String> brandNames = new ArrayList<>();
        for (BrandItem b : brandList) brandNames.add(b.name);
        if (brandNames.isEmpty()) brandNames.add("Custom Device");

        ArrayAdapter<String> brandAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, brandNames);
        brandAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spBrand.setAdapter(brandAdapter);

        spBrand.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                populateModels(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        populateModels(0);
    }

    private void populateModels(int brandIndex) {
        List<String> modelNames = new ArrayList<>();
        if (brandIndex >= 0 && brandIndex < brandList.size()) {
            for (ModelItem m : brandList.get(brandIndex).models) {
                modelNames.add(m.name);
            }
        }
        if (modelNames.isEmpty()) modelNames.add("Generic Model");

        ArrayAdapter<String> modelAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, modelNames);
        modelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spModel.setAdapter(modelAdapter);

        spModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                populateVariants(brandIndex, position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        populateVariants(brandIndex, 0);
    }

    private void populateVariants(int brandIndex, int modelIndex) {
        List<String> rams = new ArrayList<>();
        List<String> storages = new ArrayList<>();

        if (brandIndex >= 0 && brandIndex < brandList.size()) {
            BrandItem b = brandList.get(brandIndex);
            if (modelIndex >= 0 && modelIndex < b.models.size()) {
                ModelItem m = b.models.get(modelIndex);
                rams.addAll(m.rams);
                storages.addAll(m.storages);
            }
        }
        if (rams.isEmpty()) {
            rams.add("2GB"); rams.add("3GB"); rams.add("4GB"); rams.add("6GB"); rams.add("8GB"); rams.add("12GB");
        }
        if (storages.isEmpty()) {
            storages.add("64GB"); storages.add("128GB"); storages.add("256GB");
        }

        ArrayAdapter<String> ramAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, rams);
        ramAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spRam.setAdapter(ramAdapter);

        ArrayAdapter<String> stAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, storages);
        stAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spStorage.setAdapter(stAdapter);
    }

    private void selectClosestRamInSpinner(int targetGb) {
        String target = targetGb + "GB";
        for (int i = 0; i < spRam.getCount(); i++) {
            if (target.equalsIgnoreCase(String.valueOf(spRam.getItemAtPosition(i)))) {
                spRam.setSelection(i);
                return;
            }
        }
    }

    private void setupGameplaySpinners() {
        String[] modes = {"Default", "BR Sensi", "CS Sensi", "Custom Sensi"};
        String[] controls = {"Low Control", "Medium Control", "High Control"};
        String[] styles = {"Rusher", "Balanced", "Sniper"};

        spMode.setAdapter(makeAdapter(modes));
        spControl.setAdapter(makeAdapter(controls));
        spPlayStyle.setAdapter(makeAdapter(styles));
    }

    private ArrayAdapter<String> makeAdapter(String[] items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private void setupGunChips() {
        gunChipsContainer.removeAllViews();
        final List<Button> buttons = new ArrayList<>();

        for (final String gun : guns) {
            Button chip = new Button(this);
            chip.setText(gun);
            chip.setAllCaps(false);
            chip.setTextSize(12sp);
            chip.setTextColor(Color.WHITE);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(0, 0, 14, 0);
            chip.setLayoutParams(params);
            chip.setPadding(28, 14, 28, 14);

            styleChip(chip, gun.equals(selectedGun));
            chip.setOnClickListener(v -> {
                selectedGun = gun;
                tvSelectedGun.setText("Selected Gun: " + selectedGun);
                for (int i = 0; i < buttons.size(); i++) {
                    styleChip(buttons.get(i), guns[i].equals(selectedGun));
                }
            });

            gunChipsContainer.addView(chip);
            buttons.add(chip);
        }
    }

    private void styleChip(Button chip, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(24f);
        bg.setColor(selected ? Color.parseColor("#E11D2A") : Color.parseColor("#232332"));
        bg.setStroke(2, selected ? Color.parseColor("#FF7580") : Color.parseColor("#3B3B4F"));
        chip.setBackground(bg);
    }

    private void generateSensitivity(boolean useAutoDevice) {
        String brand = spBrand.getSelectedItem() != null ? spBrand.getSelectedItem().toString() : "Device";
        String model = spModel.getSelectedItem() != null ? spModel.getSelectedItem().toString() : "Model";
        String ramStr = spRam.getSelectedItem() != null ? spRam.getSelectedItem().toString() : "4GB";
        String storage = spStorage.getSelectedItem() != null ? spStorage.getSelectedItem().toString() : "128GB";

        int ramGb = parseGb(ramStr);
        if (useAutoDevice) ramGb = detectedRamGb;

        String mode = spMode.getSelectedItem().toString();
        String control = spControl.getSelectedItem().toString();
        String style = spPlayStyle.getSelectedItem().toString();

        // Low RAM needs higher base sensitivity; high RAM needs cleaner control
        int base = 178;
        if (ramGb <= 2) base = 198;
        else if (ramGb <= 3) base = 193;
        else if (ramGb <= 4) base = 186;
        else if (ramGb <= 6) base = 179;
        else if (ramGb <= 8) base = 172;
        else base = 165;

        int styleAdj = "Rusher".equals(style) ? 6 : ("Sniper".equals(style) ? -6 : 0);
        int ctrlAdj = "High Control".equals(control) ? -4 : ("Low Control".equals(control) ? 4 : 0);
        int modeAdj = "CS Sensi".equals(mode) ? 4 : ("BR Sensi".equals(mode) ? -2 : 0);

        int gunAdj = 0;
        switch (selectedGun) {
            case "Desert Eagle":
            case "M1887":
            case "M1014":
                gunAdj = 8;
                break;
            case "Woodpecker":
            case "AC80":
                gunAdj = 5;
                break;
            case "MP40":
            case "UMP":
            case "MP5":
                gunAdj = 4;
                break;
            case "AWM":
                gunAdj = -14;
                break;
            case "Charge Buster":
                gunAdj = 2;
                break;
            default:
                gunAdj = 0;
                break;
        }

        int general = clamp(base + styleAdj + ctrlAdj + modeAdj + gunAdj, 100, 200);
        int redDot = clamp(general - 8, 90, 200);
        int scope2x = clamp(general - 18, 80, 200);
        int scope4x = clamp(general - 34, 70, 200);
        int sniper = "AWM".equals(selectedGun) ? clamp(general - 55, 35, 140) : clamp(general - 52, 40, 180);
        int freeLook = clamp(general - 22, 60, 200);

        int fireBtn = 46;
        if ("Rusher".equals(style)) fireBtn = 54;
        else if ("Sniper".equals(style)) fireBtn = 38;
        if (ramGb <= 3) fireBtn += 4;
        fireBtn = clamp(fireBtn, 32, 65);

        String deviceLabel = useAutoDevice ? (detectedModel + " (Auto)") : (brand + " " + model + " • " + ramStr + "/" + storage);

        lastGeneratedText =
                "TIGERSENSI PRO GUIDE\n" +
                "Device: " + deviceLabel + "\n" +
                "Mode: " + mode + " | Gun: " + selectedGun + "\n" +
                "Control: " + control + " | Style: " + style + "\n" +
                "------------------------\n" +
                "General: " + general + "\n" +
                "Red Dot: " + redDot + "\n" +
                "2X Scope: " + scope2x + "\n" +
                "4X Scope: " + scope4x + "\n" +
                "Sniper Scope: " + sniper + "\n" +
                "Free Look: " + freeLook + "\n" +
                "Fire Button Size: " + fireBtn + "%";

        tvResult.setText(lastGeneratedText);
    }

    private int parseGb(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 4;
        }
    }

    private int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }
}
