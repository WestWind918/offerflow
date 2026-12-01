package com.offerflow.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.offerflow.common.Result;
import com.offerflow.entity.Position;
import com.offerflow.mapper.PositionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/positions")
@RequiredArgsConstructor
public class PositionController {

    private final PositionMapper positionMapper;

    @GetMapping
    public Result<IPage<Position>> page(@RequestParam(defaultValue = "1") long pageNo,
                                        @RequestParam(defaultValue = "20") long pageSize,
                                        @RequestParam(required = false) Long companyId) {
        return Result.ok(positionMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Position>lambdaQuery()
                        .eq(companyId != null, Position::getCompanyId, companyId)
                        .orderByDesc(Position::getId)));
    }

    @PostMapping
    public Result<Long> create(@RequestBody Position position) {
        positionMapper.insert(position);
        return Result.ok(position.getId());
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Position position) {
        position.setId(id);
        positionMapper.updateById(position);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        positionMapper.deleteById(id);
        return Result.ok();
    }
}
