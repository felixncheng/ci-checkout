package com.tencent.bk.devops.git.core.service.helper

import com.fasterxml.jackson.core.type.TypeReference
import com.tencent.bk.devops.atom.exception.RemoteServiceException
import com.tencent.bk.devops.git.core.pojo.GitSourceSettings
import com.tencent.bk.devops.git.core.util.GitUtil
import com.tencent.bk.devops.git.core.util.HttpUtil
import com.tencent.bk.devops.plugin.utils.JsonUtil
import org.slf4j.LoggerFactory
import sun.security.krb5.KrbException.errorMessage

/**
 * 蓝盾代码库镜像
 * */
class BkCodeGitMirrorHelper : IGitMirrorHelper {
    override fun getMirrorUrl(settings: GitSourceSettings): String? {
        with(settings) {
            val enableGithubAcc = System.getenv(BKC_GITHUB_ACC_ENV)
            logger.debug("get mirror url: $repositoryUrl , whiteProject: $bkcGithubGrayWhiteProject , $enableGithubAcc")
            // 未开启镜像
            if (enableGithubAcc != "true") {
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
            if (!isSync(repositoryName, bkcToken.orEmpty())) {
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
        private val logger = LoggerFactory.getLogger(BkCodeGitMirrorHelper::class.java)
    }
}