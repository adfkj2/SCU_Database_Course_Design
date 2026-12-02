package edu.scu.lab.mapper;

import edu.scu.lab.dto.DeviceCategoryVO;
import edu.scu.lab.entity.DeviceCategory;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface DeviceCategoryMapper {

    @Select("SELECT * FROM device_category ORDER BY category_id")
    List<DeviceCategory> findAll();

    @Select("SELECT * FROM device_category WHERE category_id = #{id}")
    DeviceCategory findById(@Param("id") Integer id);

    @Insert("""
            INSERT INTO device_category (category_name, parent_id, description)
            VALUES (#{categoryName}, #{parentId}, #{description})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "categoryId")
    int insert(DeviceCategory category);

    @Update("""
            UPDATE device_category SET category_name = #{categoryName}, parent_id = #{parentId},
                   description = #{description}
             WHERE category_id = #{categoryId}
            """)
    int update(DeviceCategory category);

    @Delete("DELETE FROM device_category WHERE category_id = #{id}")
    int delete(@Param("id") Integer id);

    @Select("SELECT COUNT(*) FROM device WHERE category_id = #{id}")
    int countDevices(@Param("id") Integer id);
}
