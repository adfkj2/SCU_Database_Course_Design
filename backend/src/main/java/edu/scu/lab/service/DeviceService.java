package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.DeviceCategoryVO;
import edu.scu.lab.dto.DeviceVO;
import edu.scu.lab.entity.Device;
import edu.scu.lab.entity.DeviceCategory;
import edu.scu.lab.entity.Lab;
import edu.scu.lab.mapper.DeviceCategoryMapper;
import edu.scu.lab.mapper.DeviceMapper;
import edu.scu.lab.mapper.LabMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private final DeviceMapper deviceMapper;
    private final DeviceCategoryMapper categoryMapper;
    private final LabMapper labMapper;

    public PageResult<DeviceVO> page(Integer categoryId, Integer labId, String status,
                                     String keyword, int page, int size) {
        int offset = (Math.max(page, 1) - 1) * size;
        List<DeviceVO> rows = deviceMapper.page(categoryId, labId, status, keyword, offset, size);
        long total = deviceMapper.countPage(categoryId, labId, status, keyword);
        return new PageResult<>(total, page, size, rows);
    }

    @Transactional
    public Device create(Device device) {
        SecurityUtils.requireManager();
        requireManagedLab(device.getLabId());
        deviceMapper.insert(device);
        return deviceMapper.findById(device.getDeviceId());
    }

    @Transactional
    public void update(Long id, Device device) {
        SecurityUtils.requireManager();
        Device exists = lockDevice(id);
        Integer sourceLabId = exists.getLabId();
        Integer targetLabId = device.getLabId();
        if (targetLabId == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "所属实验室不能为空");
        }
        // 调拨涉及两间实验室，统一锁顺序，避免相反方向的调拨互相等待。
        requireManagedLab(Math.min(sourceLabId, targetLabId));
        if (!sourceLabId.equals(targetLabId)) {
            requireManagedLab(Math.max(sourceLabId, targetLabId));
        }
        device.setDeviceId(id);
        deviceMapper.update(device);
    }

    @Transactional
    public void delete(Long id) {
        SecurityUtils.requireManager();
        Device exists = lockDevice(id);
        requireManagedLab(exists.getLabId());
        // 有报修或借用记录时外键会拒绝删除，这里提前给出可操作的建议
        if (deviceMapper.countOpenMaintenance(id) > 0) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该设备仍有未结单的报修，请先处理或改为报废");
        }
        deviceMapper.delete(id);
    }

    @Transactional
    public void scrap(Long id, String remark) {
        SecurityUtils.requireManager();
        Device exists = lockDevice(id);
        requireManagedLab(exists.getLabId());
        if ("SCRAPPED".equals(exists.getStatus())) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该设备已报废（报废不可逆）");
        }
        deviceMapper.scrap(id, remark);
    }

    private Device lockDevice(Long id) {
        Device device = deviceMapper.lockById(id);
        if (device == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        return device;
    }

    private void requireManagedLab(Integer labId) {
        if (labId == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "所属实验室不能为空");
        }
        Lab lab = labMapper.lockById(labId);
        if (lab == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        if (!SecurityUtils.isSysAdmin() && !SecurityUtils.currentUserId().equals(lab.getManagerId())) {
            throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能维护本人所辖实验室的设备");
        }
    }

    // ------------------------------------------------------------------ 分类

    /** 组装两级分类树。设备分类最多两级，故用一次查询在内存中挂接即可。 */
    public List<DeviceCategoryVO> categoryTree() {
        List<DeviceCategory> all = categoryMapper.findAll();
        Map<Integer, DeviceCategoryVO> index = new LinkedHashMap<>();
        for (DeviceCategory c : all) {
            DeviceCategoryVO vo = new DeviceCategoryVO();
            vo.setCategoryId(c.getCategoryId());
            vo.setCategoryName(c.getCategoryName());
            vo.setParentId(c.getParentId());
            vo.setDescription(c.getDescription());
            index.put(c.getCategoryId(), vo);
        }
        List<DeviceCategoryVO> roots = new ArrayList<>();
        for (DeviceCategoryVO vo : index.values()) {
            if (vo.getParentId() == null) {
                roots.add(vo);
            } else {
                DeviceCategoryVO parent = index.get(vo.getParentId());
                if (parent != null) {
                    parent.getChildren().add(vo);
                } else {
                    roots.add(vo);
                }
            }
        }
        return roots;
    }

    @Transactional
    public DeviceCategory createCategory(DeviceCategory category) {
        SecurityUtils.requireManager();
        if (category.getParentId() != null && categoryMapper.findById(category.getParentId()) == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "上级分类不存在");
        }
        categoryMapper.insert(category);
        return categoryMapper.findById(category.getCategoryId());
    }

    @Transactional
    public void updateCategory(Integer id, DeviceCategory category) {
        SecurityUtils.requireManager();
        if (categoryMapper.findById(id) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "分类不存在");
        }
        if (id.equals(category.getParentId())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "上级分类不能是自身");
        }
        category.setCategoryId(id);
        categoryMapper.update(category);
    }

    @Transactional
    public void deleteCategory(Integer id) {
        SecurityUtils.requireManager();
        if (categoryMapper.findById(id) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "分类不存在");
        }
        if (categoryMapper.countDevices(id) > 0) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该分类下仍有设备，无法删除");
        }
        categoryMapper.delete(id);
    }
}
