package com.wealthhub.wealthserver.account;

import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CashMapper {
    @Select("""
            SELECT cash_balance FROM asset_account
            WHERE user_id = #{userId} AND account_name = '投资组合' AND currency = 'USD'
            """)
    BigDecimal find(long userId);

    @Insert("""
            INSERT INTO asset_account (user_id, account_name, currency, cash_balance)
            VALUES (#{userId}, '投资组合', 'USD', #{amount})
            ON DUPLICATE KEY UPDATE cash_balance = #{amount}
            """)
    void save(long userId, BigDecimal amount);
}
