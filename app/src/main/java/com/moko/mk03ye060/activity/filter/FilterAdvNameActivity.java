package com.moko.mk03ye060.activity.filter;

import static com.moko.mk03ye060.AppConstants.TIME_OUT;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.R;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityFilterAdvNameMk03ye060Binding;
import com.moko.mk03ye060.dialog.AlertMessageDialog;
import com.moko.mk03ye060.entity.MQTTConfig;
import com.moko.mk03ye060.entity.MokoDevice;
import com.moko.mk03ye060.utils.SPUtiles;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MQTTConstants;
import com.moko.support.mk03ye060.MQTTSupport;
import com.moko.support.mk03ye060.entity.MsgConfigResult;
import com.moko.support.mk03ye060.entity.MsgReadResult;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;
import com.moko.support.mk03ye060.event.MQTTMessageArrivedEvent;

import org.eclipse.paho.client.mqttv3.MqttException;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class FilterAdvNameActivity extends BaseActivity<ActivityFilterAdvNameMk03ye060Binding> {
    private final String FILTER_ASCII = "[ -~]*";
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;

    public Handler mHandler;
    private List<String> filterAdvName = new ArrayList<>();
    private InputFilter filter;
    private boolean isWifi;

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate() {
        isWifi = getIntent().getBooleanExtra("isWifi", false);
        filter = (source, start, end, dest, dstart, dend) -> {
            if (!(source + "").matches(FILTER_ASCII)) {
                return "";
            }
            return null;
        };
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
        appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
        mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
        if (isWifi) {
            mBind.tvTitle.setText("Filter by SSID name");
            mBind.tvEditFlag.setText("Edit SSID name");
        }
        mHandler = new Handler(Looper.getMainLooper());
        getFilterAdvName();
    }

    @Override
    protected ActivityFilterAdvNameMk03ye060Binding getViewBinding() {
        return ActivityFilterAdvNameMk03ye060Binding.inflate(getLayoutInflater());
    }

    @SuppressLint("DefaultLocale")
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onMQTTMessageArrivedEvent(MQTTMessageArrivedEvent event) {
        // 更新所有设备的网络状态
        final String message = event.getMessage();
        if (TextUtils.isEmpty(message)) return;
        int msg_id;
        try {
            JsonObject object = new Gson().fromJson(message, JsonObject.class);
            JsonElement element = object.get("msg_id");
            msg_id = element.getAsInt();
        } catch (Exception e) {
            XLog.e(e);
            return;
        }
        if (msg_id == MQTTConstants.READ_MSG_ID_FILTER_ADV_NAME || msg_id == MQTTConstants.READ_MSG_ID_WIFI_SSID) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            mBind.cbPreciseMatch.setChecked(result.data.get("precise").getAsInt() == 1);
            mBind.cbReverseFilter.setChecked(result.data.get("reverse").getAsInt() == 1);
            JsonArray macList = result.data.getAsJsonArray(isWifi ? "SSID" : "name");
            int number = macList.size();
            if (number != 0) {
                int index = 1;
                for (JsonElement jsonElement : macList) {
                    filterAdvName.add(jsonElement.getAsString());
                    String advName = jsonElement.getAsString();
                    View v = LayoutInflater.from(this).inflate(R.layout.item_adv_name_filter, mBind.llDavName, false);
                    TextView title = v.findViewById(R.id.tv_adv_name_title);
                    EditText etAdvName = v.findViewById(R.id.et_adv_name);
                    if (isWifi) etAdvName.setHint("1-32 Characters");
                    etAdvName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(isWifi ? 32 : 20), filter});
                    title.setText(String.format(isWifi ? "Name%d" : "ADV Name%d", index));
                    etAdvName.setText(advName);
                    mBind.llDavName.addView(v);
                    index++;
                }
            }
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_FILTER_ADV_NAME || msg_id == MQTTConstants.CONFIG_MSG_ID_WIFI_SSID) {
            Type type = new TypeToken<MsgConfigResult<?>>() {
            }.getType();
            MsgConfigResult<?> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            if (result.result_code == 0) {
                ToastUtils.showToast(this, "Set up succeed");
            } else {
                ToastUtils.showToast(this, "Set up failed");
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceOnlineEvent(DeviceOnlineEvent event) {
        super.offline(event, mMokoDevice.mac);
    }

    public void back(View view) {
        finish();
    }

    private void getFilterAdvName() {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            finish();
        }, TIME_OUT);
        showLoadingProgressDialog();
        int msgId = isWifi ? MQTTConstants.READ_MSG_ID_WIFI_SSID : MQTTConstants.READ_MSG_ID_FILTER_ADV_NAME;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    public void onSave(View view) {
        if (isWindowLocked()) return;
        if (isValid()) {
            mHandler.postDelayed(() -> {
                dismissLoadingProgressDialog();
                ToastUtils.showToast(this, "Set up failed");
            }, TIME_OUT);
            showLoadingProgressDialog();
            saveParams();
        }
    }

    @SuppressLint("DefaultLocale")
    public void onAdd(View view) {
        if (isWindowLocked()) return;
        int count = mBind.llDavName.getChildCount();
        if (count > 9) {
            ToastUtils.showToast(this, "You can set up to 10 filters!");
            return;
        }
        View v = LayoutInflater.from(this).inflate(R.layout.item_adv_name_filter, mBind.llDavName, false);
        TextView title = v.findViewById(R.id.tv_adv_name_title);
        title.setText(String.format(isWifi ? "Name%d" : "ADV Name%d", count + 1));
        EditText etAdvName = v.findViewById(R.id.et_adv_name);
        if (isWifi) etAdvName.setHint("1-32 Characters");
        etAdvName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(isWifi ? 32 : 20), filter});
        mBind.llDavName.addView(v);
    }

    public void onDel(View view) {
        if (isWindowLocked()) return;
        final int c = mBind.llDavName.getChildCount();
        if (c == 0) {
            ToastUtils.showToast(this, "There are currently no filters to delete");
            return;
        }
        AlertMessageDialog dialog = new AlertMessageDialog();
        dialog.setTitle("Warning");
        dialog.setMessage("Please confirm whether to delete it, if yes, the last option will be deleted!");
        dialog.setOnAlertConfirmListener(() -> {
            int count = mBind.llDavName.getChildCount();
            if (count > 0) {
                mBind.llDavName.removeViewAt(count - 1);
            }
        });
        dialog.show(getSupportFragmentManager());
    }

    private void saveParams() {
        int msgId = isWifi ? MQTTConstants.CONFIG_MSG_ID_WIFI_SSID : MQTTConstants.CONFIG_MSG_ID_FILTER_ADV_NAME;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("precise", mBind.cbPreciseMatch.isChecked() ? 1 : 0);
        jsonObject.addProperty("reverse", mBind.cbReverseFilter.isChecked() ? 1 : 0);
        JsonArray macList = new JsonArray();
        for (String mac : filterAdvName)
            macList.add(mac);
        jsonObject.add(isWifi ? "SSID" : "name", macList);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    private boolean isValid() {
        final int c = mBind.llDavName.getChildCount();
        if (c > 0) {
            // 发送设置的过滤RawData
            int count = mBind.llDavName.getChildCount();
            if (count == 0) {
                ToastUtils.showToast(this, "Para Error");
                return false;
            }
            filterAdvName.clear();
            for (int i = 0; i < count; i++) {
                View v = mBind.llDavName.getChildAt(i);
                EditText etAdvName = v.findViewById(R.id.et_adv_name);
                final String advName = etAdvName.getText().toString();
                if (TextUtils.isEmpty(advName)) {
                    ToastUtils.showToast(this, "Para Error");
                    return false;
                }
                filterAdvName.add(advName);
            }
        } else {
            filterAdvName = new ArrayList<>();
        }
        return true;
    }
}
