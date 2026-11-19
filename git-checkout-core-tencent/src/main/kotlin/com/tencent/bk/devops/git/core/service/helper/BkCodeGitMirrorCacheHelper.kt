package com.tencent.bk.devops.git.core.service.helper

import com.fasterxml.jackson.core.type.TypeReference
import com.tencent.bk.devops.atom.exception.RemoteServiceException
import com.tencent.bk.devops.git.core.constant.ContextConstants.CONTEXT_FETCH_STRATEGY
import com.tencent.bk.devops.git.core.constant.GitConstants.BKC_MIRROR_GRAY_WHITE_PROJECT
import com.tencent.bk.devops.git.core.constant.GitConstants.BKC_MIRROR_TOKEN
import com.tencent.bk.devops.git.core.constant.GitConstants.ORIGIN_REMOTE_NAME
import com.tencent.bk.devops.git.core.enums.FetchStrategy
import com.tencent.bk.devops.git.core.pojo.GitSourceSettings
import com.tencent.bk.devops.git.core.service.GitCommandManager
import com.tencent.bk.devops.git.core.util.EnvHelper
import com.tencent.bk.devops.git.core.util.GitUtil
import com.tencent.bk.devops.git.core.util.HttpUtil
import com.tencent.bk.devops.plugin.utils.JsonUtil
import org.slf4j.LoggerFactory

/**
 * 蓝盾代码库镜像
 * */
class BkCodeGitMirrorCacheHelper : IGitCacheHelper {
    override fun support(
        settings: GitSourceSettings,
        git: GitCommandManager
    ): Boolean {
        val enableGithubAcc = System.getenv(BKC_GITHUB_ACC_ENV)
        val bkcGithubGrayWhiteProject = settings.sensitiveConfInfo[BKC_MIRROR_GRAY_WHITE_PROJECT]
        val repositoryUrl = settings.repositoryUrl
        logger.debug("get mirror url: $repositoryUrl , whiteProject: $bkcGithubGrayWhiteProject , $enableGithubAcc")
        // 未开启镜像
        if (enableGithubAcc != "true") {
            return false
        }
        val serverInfo = GitUtil.getServerInfo(repositoryUrl)
        // 不是github仓库
        if (!serverInfo.hostName.contains(GITHUB_HOST)) {
            return false
        }
        val repositoryName = serverInfo.repositoryName
        val whiteProjectList = bkcGithubGrayWhiteProject?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
        whiteProjectList?.let {
            // 不是白名单项目
            if (whiteProjectList.isNotEmpty() && !whiteProjectList.contains(repositoryName)) {
                return false
            }
        }
        // 判断源是否同步
        return isSync(repositoryName, settings.sensitiveConfInfo[BKC_MIRROR_TOKEN].orEmpty())
    }

    override fun getOrder(): Int {
        return FetchStrategy.MIRROR_CACHE.ordinal
    }

    override fun getName(): String {
        return FetchStrategy.MIRROR_CACHE.name
    }

    override fun download(
        settings: GitSourceSettings,
        git: GitCommandManager
    ): Boolean {
        return true
    }

    override fun config(
        settings: GitSourceSettings,
        git: GitCommandManager
    ) {
        val mirrorUrl = getMirrorUrl(settings.repositoryUrl)
        git.remoteSetUrl(ORIGIN_REMOTE_NAME, mirrorUrl)
        EnvHelper.putContext(CONTEXT_FETCH_STRATEGY, FetchStrategy.MIRROR_CACHE.name)
    }

    /**
     * 将github.com仓库地址替换为镜像地址
     */
    private fun getMirrorUrl(repositoryUrl: String): String {
        val serverInfo = GitUtil.getServerInfo(repositoryUrl)
        val repositoryName = serverInfo.repositoryName
        val mirrorUrl = "$BKC_MIRROR_URL/$repositoryName.git"
        logger.debug("use mirror url: $mirrorUrl")
        return mirrorUrl
    }

    fun isSync(repositoryName: String, bkcToken: String): Boolean {
        val repoPath = "/api/v1/repos/${GitUtil.urlEncode(repositoryName)}/mirror/pull/compare"
        val headers = mapOf(
            "X-BKCODE-PRIVATE-TOKEN" to bkcToken,
        )
        val request = HttpUtil.buildGet("$BKC_MIRROR_URL$repoPath", headers)
        try {
            return HttpUtil.retryRequest(request) { response ->
                if (response.code == 404) {
                    return@retryRequest false
                }
                val responseContent = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    logger.error(
                        "Fail to request with code ${response.code} " +
                                "message ${response.message} and response $responseContent"
                    )
                    throw RemoteServiceException("get sync detail fail", response.code, responseContent)
                }
                val result = JsonUtil.to(responseContent, object : TypeReference<Result>() {})
                result.data?.inSync == true
            }
        } catch (e: Exception) {
            logger.error("get mirror sync failed: $e")
            return false
        }
    }

    data class Result(
        val data: RepoPullMirrorRemoteCompareDTO? = null,
        val error: Error? = null
    )

    class RepoPullMirrorRemoteCompareDTO(
        val inSync: Boolean
    )

    companion object {
        private const val GITHUB_HOST = "github.com"
        private const val BKC_GITHUB_ACC_ENV = "BKC_GITHUB_ACC"
        private const val BKC_MIRROR_URL = "https://m.bkcode.woa.com"
        private val logger = LoggerFactory.getLogger(BkCodeGitMirrorCacheHelper::class.java)
    }
}
