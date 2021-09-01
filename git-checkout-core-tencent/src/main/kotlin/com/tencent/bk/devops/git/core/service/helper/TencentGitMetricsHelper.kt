package com.tencent.bk.devops.git.core.service.helper

import com.tencent.bk.devops.atom.utils.json.JsonUtil
import com.tencent.bk.devops.git.core.api.DevopsApi
import com.tencent.bk.devops.git.core.pojo.GitMetricsInfo

class TencentGitMetricsHelper: IGitMetricsHelper {

    override fun reportMetrics(atomCode: String, metricsInfo: GitMetricsInfo) {
        DevopsApi().reportAtomMetrics(atomCode = atomCode, data = JsonUtil.toJson(metricsInfo))
    }
}
