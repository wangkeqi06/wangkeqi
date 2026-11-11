package com.qilin.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.qilin.user.dto.AddressDto;
import com.qilin.user.entity.Address;
import com.qilin.user.vo.AddressVo;

import java.util.List;

/**
 * 收货地址服务接口
 */
public interface AddressService extends IService<Address> {

    /**
     * 新增地址
     */
    AddressVo add(AddressDto address);

    /**
     * 修改地址（只能改自己的）
     */
    boolean updateAddress(AddressDto address);

    /**
     * 按用户id查地址列表
     */
    List<Address> listByUserId(Long uid);

    /**
     * 当前登录用户的全部地址（转成 VO 返回）
     */
    List<AddressVo> listByLoginUser();

    /**
     * 查询地址详情（只能查自己的，下单时订单服务会调）
     */
    AddressVo detail(Long id);

    AddressVo detailForUser(Long id, Long userId);

    /**
     * 批量删除
     */
    int removeByIds(List<Long> ids);

}
