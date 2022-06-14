package com.tencent.bk.devops.git.core.service.helper

import com.tencent.bk.devops.git.core.pojo.GitSourceSettings

class TencentGitUserConfigHelper : IGitUserConfigHelper {
    override fun getUserConfig(settings: GitSourceSettings): Pair<String?, String?> {
        return with(settings) {
            when {
                !authInfo.usernameConfig.isNullOrBlank() ->
                    Pair(authInfo.usernameConfig, "${authInfo.usernameConfig}@tencent.com")
                !usernameConfig.isNullOrBlank() && !userEmailConfig.isNullOrBlank() ->
                    Pair(usernameConfig, userEmailConfig)
                else ->
                    Pair(pipelineStartUserName, "${pipelineStartUserName}@tencent.com")
            }
        }
    }
}
