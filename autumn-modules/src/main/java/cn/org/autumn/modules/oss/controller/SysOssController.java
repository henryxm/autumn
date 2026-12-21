package cn.org.autumn.modules.oss.controller;

import cn.org.autumn.config.GsonConfig;
import cn.org.autumn.modules.oss.entity.SysOssEntity;
import cn.org.autumn.modules.oss.service.SysOssService;
import cn.org.autumn.modules.sys.service.SysConfigService;
import cn.org.autumn.utils.Constant;
import cn.org.autumn.exception.AException;
import cn.org.autumn.utils.PageUtils;
import cn.org.autumn.utils.R;
import cn.org.autumn.validator.ValidatorUtils;
import cn.org.autumn.validator.group.AliyunGroup;
import cn.org.autumn.validator.group.QcloudGroup;
import cn.org.autumn.validator.group.QiniuGroup;
import cn.org.autumn.modules.oss.cloud.CloudStorageConfig;
import cn.org.autumn.modules.oss.cloud.OSSFactory;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.Date;
import java.util.Map;

@RestController
@RequestMapping("sys/oss")
public class SysOssController {
    @Autowired
    private SysOssService sysOssService;
    @Autowired
    private SysConfigService sysConfigService;

    private final static String KEY = SysConfigService.CLOUD_STORAGE_CONFIG_KEY;

    /**
     * 列表
     */
    @RequestMapping("/list")
    @RequiresPermissions("sys:oss:all")
    public R list(@RequestParam Map<String, Object> params) {
        PageUtils page = sysOssService.queryPage(params);
        return R.ok().put("page", page);
    }

    /**
     * 云存储配置信息
     */
    @RequestMapping("/config")
    @RequiresPermissions("sys:oss:all")
    public R config() {
        CloudStorageConfig config = sysConfigService.getCloudStorageConfig();
        return R.ok().put("config", config);
    }

    /**
     * 保存云存储配置信息
     */
    @RequestMapping("/saveConfig")
    @RequiresPermissions("sys:oss:all")
    public R saveConfig(@RequestBody CloudStorageConfig config) {
        //校验类型
        ValidatorUtils.validateEntity(config);

        if (config.getType() == Constant.CloudService.QINIU.getValue()) {
            //校验七牛数据
            ValidatorUtils.validateEntity(config, QiniuGroup.class);
        } else if (config.getType() == Constant.CloudService.ALIYUN.getValue()) {
            //校验阿里云数据
            ValidatorUtils.validateEntity(config, AliyunGroup.class);
        } else if (config.getType() == Constant.CloudService.QCLOUD.getValue()) {
            //校验腾讯云数据
            ValidatorUtils.validateEntity(config, QcloudGroup.class);
        }
        sysConfigService.updateValueByKey(KEY, GsonConfig.getGson().toJson(config));
        return R.ok();
    }

    /**
     * 上传文件
     */
    @RequestMapping("/upload")
    @RequiresPermissions("sys:oss:all")
    public R upload(@RequestParam("file") MultipartFile file) throws Exception {
        if (file.isEmpty()) {
            throw new AException("上传文件不能为空");
        }
        String original = file.getOriginalFilename();
        if (original == null || !original.contains("."))
            throw new AException("文件类型不受支持");
        String suffix = original.substring(original.lastIndexOf(".")).toLowerCase();
        if (!isAllowedSuffix(suffix))
            throw new AException("文件类型不受支持");
        byte[] bytes = file.getBytes();
        if (!matchesContent(suffix, bytes))
            throw new AException("文件内容与类型不符");

        //上传文件
        String url = OSSFactory.build().uploadSuffix(bytes, suffix);

        //保存文件信息
        SysOssEntity ossEntity = new SysOssEntity();
        ossEntity.setUrl(url);
        ossEntity.setCreateDate(new Date());
        sysOssService.save(ossEntity);
        return R.ok().put("url", url);
    }

    /**
     * 删除
     */
    @RequestMapping("/delete")
    @RequiresPermissions("sys:oss:all")
    public R delete(@RequestBody Long[] ids) {
        sysOssService.removeBatchByIds(Arrays.asList(ids));
        return R.ok();
    }

    private boolean isAllowedSuffix(String suffix) {
        return ".jpg".equals(suffix) || ".jpeg".equals(suffix) || ".png".equals(suffix) || ".gif".equals(suffix)
                || ".webp".equals(suffix) || ".pdf".equals(suffix) || ".txt".equals(suffix) || ".csv".equals(suffix)
                || ".zip".equals(suffix) || ".doc".equals(suffix) || ".docx".equals(suffix)
                || ".xls".equals(suffix) || ".xlsx".equals(suffix) || ".mp4".equals(suffix);
    }

    private boolean matchesContent(String suffix, byte[] data) {
        if (data == null || data.length == 0)
            return false;
        if (".txt".equals(suffix) || ".csv".equals(suffix))
            return isPlainText(data);
        if (data.length < 4)
            return false;
        if (".jpg".equals(suffix) || ".jpeg".equals(suffix))
            return data[0] == (byte) 0xFF && data[1] == (byte) 0xD8 && data[2] == (byte) 0xFF;
        if (".png".equals(suffix))
            return data[0] == (byte) 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47;
        if (".gif".equals(suffix))
            return data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8';
        if (".webp".equals(suffix))
            return data.length >= 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F' && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
        if (".pdf".equals(suffix))
            return data[0] == '%' && data[1] == 'P' && data[2] == 'D' && data[3] == 'F';
        if (".zip".equals(suffix) || ".docx".equals(suffix) || ".xlsx".equals(suffix))
            return data[0] == 'P' && data[1] == 'K';
        if (".mp4".equals(suffix))
            return data.length >= 8 && data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p';
        if (".doc".equals(suffix) || ".xls".equals(suffix))
            return (data[0] == (byte) 0xD0 && data[1] == (byte) 0xCF && data[2] == 0x11 && data[3] == (byte) 0xE0)
                    || (data[0] == 'P' && data[1] == 'K');
        return false;
    }

    private boolean isPlainText(byte[] data) {
        int limit = Math.min(data.length, 512);
        for (int i = 0; i < limit; i++) {
            if (data[i] == 0)
                return false;
        }
        return true;
    }
}
