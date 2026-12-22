package app.phonelimit.data

import android.app.admin.DeviceAdminReceiver

/** 이 앱을 기기 관리자로 등록하는 자리. 등록만으로 강제 중지가 막히므로 하는 일도 요구하는 정책도 없다. */
class DeviceAdmin : DeviceAdminReceiver()
