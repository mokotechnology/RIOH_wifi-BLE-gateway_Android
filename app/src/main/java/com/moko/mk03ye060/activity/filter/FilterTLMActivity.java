package com.moko.mk03ye060.activity.filter;

import static com.moko.mk03ye060.AppConstants.TIME_OUT;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityFilterTlmMk03ye060Binding;
import com.moko.mk03ye060.dialog.BottomDialog;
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
import java.util.Arrays;

public class FilterTLMActivity extends BaseActivity<ActivityFilterTlmMk03ye060Binding> {
    private MokoDevice mMokoDevice;
    private MQTTConfig appMqttConfig;
    private String mAppTopic;
    public Handler mHandler;
    private final String[] mValues = {"version 0", "version 1", "all"};
    private int mSelected;

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        String mqttConfigAppStr = SPUtiles.getStringValue(this, AppConstants.SP_KEY_MQTT_CONFIG_APP, "");
        appMqttConfig = new Gson().fromJson(mqttConfigAppStr, MQTTConfig.class);
        mAppTopic = TextUtils.isEmpty(appMqttConfig.topicPublish) ? mMokoDevice.topicSubscribe : appMqttConfig.topicPublish;
        mHandler = new Handler(Looper.getMainLooper());
        getFilterTlm();
    }

    @Override
    protected ActivityFilterTlmMk03ye060Binding getViewBinding() {
        return ActivityFilterTlmMk03ye060Binding.inflate(getLayoutInflater());
    }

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
        if (msg_id == MQTTConstants.READ_MSG_ID_FILTER_TLM) {
            Type type = new TypeToken<MsgReadResult<JsonObject>>() {
            }.getType();
            MsgReadResult<JsonObject> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
            dismissLoadingProgressDialog();
            mHandler.removeMessages(0);
            mBind.cbTlm.setChecked(result.data.get("switch_value").getAsInt() == 1);
            mSelected = result.data.get("tlm_version").getAsInt();
            mBind.tvTlmVersion.setText(mValues[mSelected]);
        } else if (msg_id == MQTTConstants.CONFIG_MSG_ID_FILTER_TLM) {
            Type type = new TypeToken<MsgConfigResult<?>>() {
            }.getType();
            MsgConfigResult<?> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac))
                return;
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

    private void getFilterTlm() {
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            finish();
        }, TIME_OUT);
        showLoadingProgressDialog();
        int msgId = MQTTConstants.READ_MSG_ID_FILTER_TLM;
        String message = assembleReadCommon(msgId, mMokoDevice.mac);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    public void onBack(View view) {
        finish();
    }

    public void onSave(View view) {
        if (isWindowLocked()) return;
        mHandler.postDelayed(() -> {
            dismissLoadingProgressDialog();
            ToastUtils.showToast(this, "Set up failed");
        }, TIME_OUT);
        showLoadingProgressDialog();
        saveParams();
    }

    private void saveParams() {
        int msgId = MQTTConstants.CONFIG_MSG_ID_FILTER_TLM;
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("switch_value", mBind.cbTlm.isChecked() ? 1 : 0);
        jsonObject.addProperty("tlm_version", mSelected);
        String message = assembleWriteCommonData(msgId, mMokoDevice.mac, jsonObject);
        try {
            MQTTSupport.getInstance().publish(mAppTopic, message, msgId, appMqttConfig.qos);
        } catch (MqttException e) {
            XLog.e(e);
        }
    }

    public void onTLMVersion(View view) {
        if (isWindowLocked()) return;
        BottomDialog dialog = new BottomDialog();
        dialog.setDatas(new ArrayList<>(Arrays.asList(mValues)), mSelected);
        dialog.setListener(value -> {
            mSelected = value;
            mBind.tvTlmVersion.setText(mValues[value]);
        });
        dialog.show(getSupportFragmentManager());
    }
}
