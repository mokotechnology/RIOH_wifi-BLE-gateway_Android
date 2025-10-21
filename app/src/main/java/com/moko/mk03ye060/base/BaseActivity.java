package com.moko.mk03ye060.base;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;

import com.elvishew.xlog.XLog;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.moko.mk03ye060.activity.GuideActivity;
import com.moko.mk03ye060.dialog.LoadingDialog;
import com.moko.mk03ye060.dialog.LoadingMessageDialog;
import com.moko.support.mk03ye060.entity.MsgConfigReq;
import com.moko.support.mk03ye060.entity.MsgDeviceInfo;
import com.moko.support.mk03ye060.entity.MsgReadReq;
import com.moko.support.mk03ye060.event.DeviceOnlineEvent;

import org.greenrobot.eventbus.EventBus;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

public abstract class BaseActivity<VM extends ViewBinding> extends AppCompatActivity {
    protected VM mBind;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isDarkStatusBar())
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        mBind = getViewBinding();
        setContentView(mBind.getRoot());
        if (registerEvent()) EventBus.getDefault().register(this);
        onCreate();
    }

    protected boolean isDarkStatusBar() {
        return false;
    }

    protected void onCreate() {
    }

    protected boolean registerEvent() {
        return true;
    }

    protected abstract VM getViewBinding();

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (EventBus.getDefault().isRegistered(this))
            EventBus.getDefault().unregister(this);
    }

    // 记录上次页面控件点击时间,屏蔽无效点击事件
    protected long mLastOnClickTime = 0;

    public boolean isWindowLocked() {
        long current = SystemClock.elapsedRealtime();
        if (current - mLastOnClickTime > 500) {
            mLastOnClickTime = current;
            return false;
        } else {
            return true;
        }
    }

    private LoadingDialog mLoadingDialog;

    protected void showLoadingProgressDialog() {
        if (null != mLoadingDialog && mLoadingDialog.isAdded() && !mLoadingDialog.isDetached()) {
            mLoadingDialog.dismissAllowingStateLoss();
        }
        mLoadingDialog = null;
        mLoadingDialog = new LoadingDialog();
        if (!mLoadingDialog.isAdded())
            mLoadingDialog.show(getSupportFragmentManager());
    }

    protected void dismissLoadingProgressDialog() {
        if (mLoadingDialog != null && mLoadingDialog.isAdded() && !mLoadingDialog.isDetached()) {
            mLoadingDialog.dismissAllowingStateLoss();
            mLoadingDialog = null;
        }
    }

    public LoadingMessageDialog mLoadingMessageDialog;

    public void showLoadingMessageDialog(String message) {
        mLoadingMessageDialog = new LoadingMessageDialog();
        mLoadingMessageDialog.setMessage(message);
        mLoadingMessageDialog.show(getSupportFragmentManager());
    }

    public void showLoadingMessageDialog(String message, boolean isAutoDismiss) {
        mLoadingMessageDialog = new LoadingMessageDialog();
        mLoadingMessageDialog.setMessage(message);
        mLoadingMessageDialog.setAutoDismiss(isAutoDismiss);
        mLoadingMessageDialog.show(getSupportFragmentManager());
    }

    public void dismissLoadingMessageDialog() {
        if (mLoadingMessageDialog != null)
            mLoadingMessageDialog.dismissAllowingStateLoss();
    }

    public boolean isWriteStoragePermissionOpen() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    public boolean isLocationPermissionOpen() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    public void offline(DeviceOnlineEvent event, String deviceMac) {
        String mac = event.getMac();
        if (!deviceMac.equals(mac))
            return;
        boolean online = event.isOnline();
        if (!online)
            finish();
    }


    public String assembleReadCommon(int msgId, String mac) {
        MsgReadReq readReq = new MsgReadReq();
        MsgDeviceInfo deviceInfo = new MsgDeviceInfo();
        deviceInfo.mac = mac;
        readReq.device_info = deviceInfo;
        readReq.msg_id = msgId;
        String message = new Gson().toJson(readReq);
        XLog.e("app_to_device--->" + message);
        return message;
    }

    public String assembleWriteCommonData(int msgId, String mac, JsonObject jsonObject) {
        MsgConfigReq<JsonObject> configReq = new MsgConfigReq<>();
        MsgDeviceInfo deviceInfo = new MsgDeviceInfo();
        deviceInfo.mac = mac;
        configReq.device_info = deviceInfo;
        configReq.msg_id = msgId;
        configReq.data = jsonObject;
        String message = new Gson().toJson(configReq);
        XLog.e("app_to_device--->" + message);
        return message;
    }
}
