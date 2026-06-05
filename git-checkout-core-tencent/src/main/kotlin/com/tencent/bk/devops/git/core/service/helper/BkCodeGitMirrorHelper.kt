package com.tencent.bk.devops.git.core.service.helper

import com.fasterxml.jackson.core.type.TypeReference
import com.tencent.bk.devops.git.core.pojo.GitSourceSettings
import com.tencent.bk.devops.git.core.util.GitUtil
import com.tencent.bk.devops.git.core.util.HttpUtil
import com.tencent.bk.devops.plugin.utils.JsonUtil
import org.slf4j.LoggerFactory

/**
 * 蓝盾代码库镜像
 * */
class BkCodeGitMirrorHelper : IGitMirrorHelper {
    override fun getMirrorUrl(settings: GitSourceSettings): String? {
        with(settings) {
            val bkcToken = mirrorUrl.orEmpty() // 避免token参数外传，所以这里用url传递token
            settings.mirrorUrl = null
            logger.info("get mirror url: $repositoryUrl , whiteProject: $bkcGithubGrayWhiteProject , ${System.getenv(BKC_GITHUB_ACC_ENV)}")
            // 未开启镜像
            if (System.getenv(BKC_GITHUB_ACC_ENV) != "true") {
                return null
            }
            val serverInfo = GitUtil.getServerInfo(repositoryUrl)
            // 不是github仓库
            if (!serverInfo.hostName.contains(GITHUB_HOST)) {
                return null
            }
            val repositoryName = serverInfo.repositoryName
            val whiteProjectList = bkcGithubGrayWhiteProject?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
            whiteProjectList?.let {
                // 不是白名单项目
                if (whiteProjectList.isNotEmpty() && !whiteProjectList.contains(repositoryName)) {
                    return null
                }
            }
            // 未同步
            if (!isSync(repositoryName, bkcToken)) {
                return null
            }
            return getMirrorUrl(repositoryUrl)
        }
    }

    /**
     * 将github.com仓库地址替换为镜像地址
     */
    private fun getMirrorUrl(repositoryUrl: String): String {
        val serverInfo = GitUtil.getServerInfo(repositoryUrl)
        val repositoryName = serverInfo.repositoryName
        val mirrorUrl = "$BKC_MIRROR_URL/$repositoryName.git"
        logger.info("use mirror url: $mirrorUrl")
        return mirrorUrl
    }

    fun isSync(repositoryName: String, bkcToken: String): Boolean {
        val repoPath = "/api/v1/repos/${GitUtil.urlEncode(repositoryName)}/mirror/pull/compare"
        val headers = mapOf(
            "X-BKCODE-PRIVATE-TOKEN" to bkcToken,
        )
        val request = HttpUtil.buildGet("$BKC_MIRROR_URL$repoPath", headers)
        try {
            val responseBody = HttpUtil.retryRequest(request, "get mirror sync failed")
            logger.debug("get mirror sync: $responseBody")
            val result = JsonUtil.to(responseBody, object : TypeReference<Result>() {})
            return result.data?.inSync == true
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
        private val logger = LoggerFactory.getLogger(BkCodeGitMirrorHelper::class.java)
    }
}