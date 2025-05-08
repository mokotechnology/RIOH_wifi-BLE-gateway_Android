package com.moko.mk03ye060.activity.set;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.text.TextUtils;
import android.view.View;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.moko.mk03ye060.AppConstants;
import com.moko.mk03ye060.R;
import com.moko.mk03ye060.activity.WifiScanFilterActivity;
import com.moko.mk03ye060.adapter.WifiFilterUploadAdapter;
import com.moko.mk03ye060.base.BaseActivity;
import com.moko.mk03ye060.databinding.ActivityWifiFilterUploadBinding;
import com.moko.mk03ye060.entity.MokoDevice;
import com.moko.mk03ye060.entity.WifiFilterUploadBean;
import com.moko.mk03ye060.utils.ToastUtils;
import com.moko.support.mk03ye060.MQTTConstants;
import com.moko.support.mk03ye060.MQTTSupport;
import com.moko.support.mk03ye060.entity.MsgNotify;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;
import com.moko.support.mk03ye060.event.MQTTMessageArrivedEvent;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * @author: jun.liu
 * @date: 2025/5/7 15:05
 * @des:
 */
public class WifiFilterUploadActivity extends BaseActivity<ActivityWifiFilterUploadBinding> {
    private MokoDevice mMokoDevice;
    private final WifiFilterUploadAdapter adapter = new WifiFilterUploadAdapter();
    private final List<WifiFilterUploadBean.WifiData> data = new LinkedList<>();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    @Override
    protected ActivityWifiFilterUploadBinding getViewBinding() {
        return ActivityWifiFilterUploadBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate() {
        mMokoDevice = (MokoDevice) getIntent().getSerializableExtra(AppConstants.EXTRA_KEY_DEVICE);
        assert null != mMokoDevice;
        mBind.tvTitle.setText(mMokoDevice.name);
        adapter.openLoadAnimation();
        mBind.rvList.setAdapter(adapter);
        mBind.tvWifiDataFilter.setOnClickListener(v -> {
            if (isWindowLocked()) return;
            if (!MQTTSupport.getInstance().isConnected()) {
                ToastUtils.showToast(this, R.string.network_error);
                return;
            }
            Intent intent = new Intent(this, WifiScanFilterActivity.class);
            intent.putExtra(AppConstants.EXTRA_KEY_DEVICE, mMokoDevice);
            startActivity(intent);
        });
    }

    public void onBack(View view) {
        finish();
    }

    @SuppressLint("SetTextI18n")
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
        if (msg_id == MQTTConstants.NOTIFY_MSG_ID_WIFI_FILTER_UPLOAD) {
            Type type = new TypeToken<MsgNotify<WifiFilterUploadBean>>() {
            }.getType();
            MsgNotify<WifiFilterUploadBean> result = new Gson().fromJson(message, type);
            if (!mMokoDevice.mac.equalsIgnoreCase(result.device_info.mac)) return;
            String lastTime = sdf.format(new Date(result.data.timestamp));
            data.addAll(0, result.data.wifi_data);
            mBind.tvUpdateTime.setText("Last update time：" + lastTime);
            mBind.tvTotal.setText("Total " + data.size() + " pieces of data");
            adapter.replaceData(data);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onDeviceOnlineEvent(DeviceOnlineEvent event) {
        super.offline(event, mMokoDevice.mac);
    }
}
