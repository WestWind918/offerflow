package com.offerflow.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.offerflow.common.BusinessException;
import com.offerflow.common.Result;
import com.offerflow.entity.Company;
import com.offerflow.mapper.CompanyMapper;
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
@RequestMapping("/api/companies")
@RequiredArgsConstructor
public class CompanyController {

    private final CompanyMapper companyMapper;

    @GetMapping
    public Result<IPage<Company>> page(@RequestParam(defaultValue = "1") long pageNo,
                                       @RequestParam(defaultValue = "20") long pageSize,
                                       @RequestParam(required = false) String keyword) {
        return Result.ok(companyMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Company>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), Company::getName, keyword)
                        .orderByDesc(Company::getId)));
    }

    @PostMapping
    public Result<Long> create(@RequestBody Company company) {
        companyMapper.insert(company);
        return Result.ok(company.getId());
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Company company) {
        company.setId(id);
        companyMapper.updateById(company);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        if (companyMapper.deleteById(id) == 0) {
            throw new BusinessException(404, "公司不存在");
        }
        return Result.ok();
    }
}
