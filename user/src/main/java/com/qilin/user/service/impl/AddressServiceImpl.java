package com.qilin.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.user.dao.AddressDao;
import com.qilin.user.dto.AddressDto;
import com.qilin.user.entity.Address;
import com.qilin.user.service.AddressService;
import com.qilin.user.service.AddressValidator;
import com.qilin.user.vo.AddressVo;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 收货地址服务实现
 *
 * 业务规则（这些规则是"产品逻辑"，不是技术逻辑，写代码前要先想清楚）：
 *   1. 一个用户可以有多个地址，但同一时刻只有一个"默认地址"
 *   2. 用户只能操作自己的地址
 *   3. 删掉默认地址后，要把剩下的第一个地址补成默认地址
 */
@Service("addressService")
public class AddressServiceImpl extends ServiceImpl<AddressDao, Address> implements AddressService {

    /**
     * 新增地址
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AddressVo add(AddressDto addressDto) {
        AddressValidator.validate(addressDto);
        Address address = new Address();
        BeanUtils.copyProperties(addressDto, address);

        // 用户 id 从 token 里取，绝对不能让前端传（否则能给别人的账号加地址）
        Long userId = LoginUserHolder.get().getId();
        address.setUserId(userId);
        address.setCreateTime(new Date());
        if (address.getDefaultStatus() == null) {
            address.setDefaultStatus(0);
        }

        // 如果这次新增的是默认地址，先把该用户其它默认地址取消掉
        if (address.getDefaultStatus() == 1) {
            clearDefault(userId);
        }

        save(address);

        AddressVo addressVo = new AddressVo();
        BeanUtils.copyProperties(address, addressVo);
        return addressVo;
    }

    /**
     * 修改地址
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateAddress(AddressDto addressDto) {
        AddressValidator.validate(addressDto);
        Long userId = LoginUserHolder.get().getId();
        Address old = getById(addressDto.getId());
        if (old == null || !userId.equals(old.getUserId())) {
            return false;
        }
        if (addressDto.getDefaultStatus() != null && addressDto.getDefaultStatus() == 1) {
            clearDefault(userId);
        }
        Address address = new Address();
        BeanUtils.copyProperties(addressDto, address);
        address.setUserId(userId);
        return updateById(address);
    }

    /**
     * 根据用户ID查询
     */
    @Override
    public List<Address> listByUserId(Long uid) {
        LambdaQueryWrapper<Address> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Address::getUserId, uid);
        return list(wrapper);
    }

    /**
     * 返回当前登录用户的全部收货地址，转化为视图对象
     */
    @Override
    public List<AddressVo> listByLoginUser() {
        List<Address> list = listByUserId(LoginUserHolder.get().getId());
        return list.stream().map(obj -> {
            AddressVo addressVo = new AddressVo();
            BeanUtils.copyProperties(obj, addressVo);
            return addressVo;
        }).collect(Collectors.toList());
    }

    /**
     * 查询地址详情：不是自己的地址一律当作不存在（防止通过猜 id 看到别人的地址）
     */
    @Override
    public AddressVo detail(Long id) {
        return detailForUser(id, LoginUserHolder.get().getId());
    }

    @Override
    public AddressVo detailForUser(Long id, Long userId) {
        if (id == null || userId == null) {
            return null;
        }
        Address address = getById(id);
        if (address == null || !userId.equals(address.getUserId())) {
            return null;
        }
        AddressVo addressVo = new AddressVo();
        BeanUtils.copyProperties(address, addressVo);
        return addressVo;
    }

    /**
     * 删除指定地址信息
     * 如果删除的是默认地址，则把用户的第一个地址重新设为默认
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int removeByIds(List<Long> ids) {
        // 空列表要提前返回：否则 MyBatis 会拼出 delete ... where id in () 这种非法 SQL
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        // 只删属于自己的地址，避免越权删别人的
        Long userId = LoginUserHolder.get().getId();
        LambdaQueryWrapper<Address> ownWrapper = new LambdaQueryWrapper<>();
        ownWrapper.eq(Address::getUserId, userId).in(Address::getId, ids);
        int i = baseMapper.delete(ownWrapper);

        // 检查还有没有默认地址
        LambdaQueryWrapper<Address> defaultWrapper = new LambdaQueryWrapper<>();
        defaultWrapper.eq(Address::getUserId, userId).eq(Address::getDefaultStatus, 1);
        long exists = count(defaultWrapper);
        if (exists == 0) {
            List<Address> list = listByUserId(userId);
            Address firstAddr = CollectionUtils.firstElement(list);
            if (firstAddr != null) {
                LambdaUpdateWrapper<Address> updateWrapper = new LambdaUpdateWrapper<>();
                updateWrapper.eq(Address::getUserId, userId);
                updateWrapper.eq(Address::getId, firstAddr.getId());
                updateWrapper.set(Address::getDefaultStatus, 1);
                update(updateWrapper);
            }
        }
        return i;
    }

    /**
     * 把这个用户的所有地址的默认标记清成 0
     */
    private void clearDefault(Long userId) {
        LambdaUpdateWrapper<Address> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Address::getUserId, userId);
        wrapper.eq(Address::getDefaultStatus, 1);
        wrapper.set(Address::getDefaultStatus, 0);
        update(wrapper);
    }
}
