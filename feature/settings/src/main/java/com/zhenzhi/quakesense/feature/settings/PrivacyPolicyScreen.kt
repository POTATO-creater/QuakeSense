package com.zhenzhi.quakesense.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.SectionCard

/**
 * 隐私政策页（v0.1.0 新增）。
 *
 * 上架合规必需：明确说明收集什么、不收集什么、权限用途、第三方数据源。
 * 文案与 docs/PRIVACY.md 保持一致，改文案请两边同步。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("隐私政策", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconActionButton(
                        icon = QuakeIcons.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "更新日期：2026-12-19 · 生效版本：v0.1.0 及以后",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "一、我们是谁",
                body = "「震知 QuakeSense」（以下简称本应用）是由个人开发者维护的公益性质地震信息 Aggregation 应用，" +
                    "非官方应用。本应用不提供地震预警的官方保证，所有信息仅供参考，紧急情况请以当地官方机构发布为准。",
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "二、我们不收集什么",
                body = "本应用不需要注册账号，不收集姓名、手机号、邮箱、通讯录、短信、照片、设备标识符（IMEI/Android ID）" +
                    "等个人身份信息；不接入广告 SDK；不做用户画像；不向任何第三方出售或共享用户数据。",
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "三、本地保存的数据",
                body = "地震列表缓存、数据源开关、提醒阈值、主题、定位方式等设置只保存在你的设备本地（Room 数据库 / DataStore），" +
                    "卸载应用即全部清除。本应用不做云端备份。",
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "四、权限与用途",
                body = "· 网络权限：拉取公开地震数据与检查更新。\n" +
                    "· 位置权限（可选）：仅用于在地图上标出你的位置和「附近地震」计算，坐标只在本机处理；" +
                    "选择「系统定位」时坐标不会上传。选择「IP 定位」时会请求公开接口按 IP 反查城市级位置，该请求会携带你的公网 IP。\n" +
                    "· 通知权限（可选）：发送地震预警和速报提醒。\n" +
                    "· 安装未知应用权限（可选）：应用内自更新安装新版本 APK。\n" +
                    "以上权限均可拒绝或随时在系统设置中关闭。",
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "五、第三方数据源与地图",
                body = "本应用会直接访问以下公开、免鉴权的数据接口，请求时服务器可见你的 IP 地址与常规 HTTP 信息：" +
                    "Wolfx Open API（api.wolfx.jp）、USGS（earthquake.usgs.gov）、EMSC（seismicportal.eu）、" +
                    "ExpTech（api.core.exptech.dev）、中国香港天文台（data.weather.gov.hk）、" +
                    "SeisJS 测站（wss://seisjs.wolfx.jp）、高德地图瓦片与 GitHub（更新清单与 APK）。" +
                    "本应用不控制这些第三方的隐私实践。",
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "六、未成年人",
                body = "本应用不含面向未成年人的诱导性内容，不收集任何未成年人个人信息。如对隐私有疑问，" +
                    "可通过项目主页的 Issues 联系我们。",
            )
            Spacer(Modifier.height(12.dp))

            PolicySection(
                title = "七、政策更新",
                body = "本政策如有变更，会在本页面和应用更新说明中同步。继续使用即表示你同意更新后的政策。",
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    SectionCard(title = title) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
