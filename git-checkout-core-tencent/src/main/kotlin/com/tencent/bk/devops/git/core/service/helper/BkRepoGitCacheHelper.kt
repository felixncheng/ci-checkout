package com.tencent.bk.devops.git.core.service.helper

import com.tencent.bk.devops.atom.common.ArtifactoryType
import com.tencent.bk.devops.git.core.constant.ContextConstants
import com.tencent.bk.devops.git.core.enums.FetchStrategy
import com.tencent.bk.devops.git.core.exception.RetryException
import com.tencent.bk.devops.git.core.pojo.GitSourceSettings
import com.tencent.bk.devops.git.core.service.GitCommandManager
import com.tencent.bk.devops.git.core.util.CompressUtil
import com.tencent.bk.devops.git.core.util.EnvHelper
import com.tencent.bk.devops.git.core.util.GitUtil
import com.tencent.bk.devops.plugin.api.impl.ArtifactoryApi
import com.tencent.bk.devops.plugin.pojo.Result
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

class BkRepoGitCacheHelper : IGitCacheHelper {

    companion object {
        private val logger = LoggerFactory.getLogger(BkRepoGitCacheHelper::class.java)
    }

    override fun support(
        settings: GitSourceSettings,
        git: GitCommandManager
    ): Boolean {
        return !settings.cachePath.isNullOrBlank()
    }

    override fun getName(): String {
        return FetchStrategy.BKREPO_CACHE.name
    }

    override fun getOrder(): Int {
        return FetchStrategy.BKREPO_CACHE.ordinal
    }

    override fun download(
        settings: GitSourceSettings,
        git: GitCommandManager
    ): Boolean {
        val cachePath = settings.cachePath
        val repositoryPath = settings.repositoryPath
        val repositoryUrl = settings.repositoryUrl
        val tmpFile = Files.createTempDirectory("_checkout").toFile()
        val cacheLockFile = Paths.get(repositoryPath, ".git", "cache.lock").toFile()
        try {
            val repositoryName = GitUtil.getServerInfo(repositoryUrl).repositoryName
            val fileDir = repositoryName.substring(0, repositoryName.lastIndexOf("/"))
            val tarFileName = "$repositoryName.tar.gz"
            // 1. 下载.git压缩文件到临时目录
            val result = downloadFileRetry(
                artifactoryType = ArtifactoryType.CUSTOM_DIR.name,
                path = "$cachePath/$tarFileName",
                saveDir = tmpFile.absolutePath
            )
            if (result.isNotOk() || result.data == null || result.data!!.isEmpty()) {
                return false
            }
            // 2. 解压文件
            // 创建缓存文件,判断拉取制品是否成功,如果不成功需要清空工作空间
            cacheLockFile.parentFile.mkdirs()
            cacheLockFile.createNewFile()
            CompressUtil.deCompressTarGzip(sourcePath = result.data!!.first(), targetPath = repositoryPath)
            // 3. 读取.git/packed-files获取pack目录下文件名
            val packedFileNames = mutableListOf<String>()
            val packedFiles = File(File(repositoryPath, ".git"), "packed-files")
            packedFiles.useLines { lines ->
                lines.forEach { fileName -> packedFileNames.add(fileName) }
            }
            logger.info("packed files list: $packedFileNames")
            val packedFilePath = Paths.get(repositoryPath, ".git", "objects", "pack").normalize().toString()
            // 下载pack文件
            packedFileNames.forEach { fileName ->
                logger.info("download packed file: $fileName")
                downloadFileRetry(
                    artifactoryType = ArtifactoryType.CUSTOM_DIR.name,
                    path = "$cachePath/$fileDir/pack/$fileName",
                    saveDir = packedFilePath
                )
                if (result.isNotOk() || result.data == null || result.data!!.isEmpty()) {
                    return false
                }
            }
            EnvHelper.putContext(ContextConstants.CONTEXT_FETCH_STRATEGY, FetchStrategy.BKREPO_CACHE.name)
            return true
        } catch (ignore: Throwable) {
            logger.error("download from cache repo failed:${ignore.message}")
            return false
        } finally {
            if (cacheLockFile.exists()) {
                cacheLockFile.delete()
            }
            tmpFile.deleteRecursively()
        }
    }

    override fun config(settings: GitSourceSettings, git: GitCommandManager) = Unit

    private fun downloadFileRetry(
        artifactoryType: String,
        path: String,
        saveDir: String
    ): Result<List<String>> {
        return RetryHelper().execute {
            try {
                val file = File(saveDir, path)
                if (file.exists()) {
                    file.delete()
                }
                ArtifactoryApi().downloadArtifactoryFileToLocal(
                    artifactoryType = artifactoryType,
                    path = path,
                    saveDir = saveDir
                )
            } catch (ignore: Throwable) {
                throw RetryException(errorMsg = ignore.message ?: "制品库下载错误")
            }
        }
    }
}
