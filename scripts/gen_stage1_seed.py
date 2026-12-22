# -*- coding: utf-8 -*-
"""Generate idempotent seed SQL for stage 1 system actions and templates."""

ACTIONS = [
    # name, category, muscle_group, equipment, description, action_type, weight_type
    ("杠铃卧推", "力量训练", "胸部", "杠铃", "杠铃平板卧推，主要发展胸大肌", 2, 3),
    ("哑铃卧推", "力量训练", "胸部", "哑铃", "哑铃平板卧推，发展胸大肌与稳定性", 1, 2),
    ("俯卧撑", "力量训练", "胸部", "自重", "自重俯卧撑，发展胸部与核心", 3, 4),
    ("引体向上", "力量训练", "背部", "自重", "自重引体向上，发展背阔肌", 3, 4),
    ("高位下拉", "力量训练", "背部", "器械", "器械高位下拉，发展背阔肌", 1, 0),
    ("坐姿划船", "力量训练", "背部", "器械", "器械坐姿划船，发展背部厚度", 1, 0),
    ("单臂哑铃划船", "力量训练", "背部", "哑铃", "单臂哑铃划船，发展单侧背部", 0, 1),
    ("杠铃深蹲", "力量训练", "腿部", "杠铃", "杠铃深蹲，发展下肢力量", 2, 3),
    ("高脚杯深蹲", "力量训练", "腿部", "哑铃", "高脚杯深蹲，适合学习深蹲动作", 1, 2),
    ("罗马尼亚硬拉", "力量训练", "腿部", "杠铃", "罗马尼亚硬拉，发展腘绳肌与臀部", 2, 3),
    ("哑铃弓步蹲", "力量训练", "腿部", "哑铃", "哑铃弓步蹲，发展单侧下肢力量", 1, 2),
    ("哑铃肩推", "力量训练", "肩部", "哑铃", "哑铃坐姿肩推，发展三角肌", 1, 2),
    ("哑铃侧平举", "力量训练", "肩部", "哑铃", "哑铃侧平举，发展三角肌中束", 1, 2),
    ("哑铃弯举", "力量训练", "手臂", "哑铃", "哑铃弯举，发展肱二头肌", 1, 2),
    ("哑铃锤式弯举", "力量训练", "手臂", "哑铃", "锤式弯举，发展肱肌与前臂", 1, 2),
    ("哑铃过顶臂屈伸", "力量训练", "手臂", "哑铃", "过顶臂屈伸，发展肱三头肌", 1, 2),
    ("平板支撑", "核心训练", "核心", "自重", "平板支撑，发展核心稳定性", 3, 4),
]

TEMPLATES = [
    {
        "name": "一周三练（全身循环）",
        "description": "适合初学者的三天全身循环，动作基础、恢复充分。",
        "goal": "增肌",
        "experience": 1,
        "equipment": "杠铃,哑铃,自重",
        "frequency": 3,
        "difficulty": 1,
        "difficulty_reason": "每周3天，动作以基础复合动作为主，适合初学者。",
        "items": [
            (1, "杠铃卧推", 3, 8, 20.00, 1),
            (1, "哑铃卧推", 3, 10, 8.00, 2),
            (1, "哑铃肩推", 3, 8, 6.00, 3),
            (1, "哑铃过顶臂屈伸", 3, 10, 5.00, 4),
            (2, "引体向上", 3, 6, 0.00, 1),
            (2, "坐姿划船", 3, 10, 20.00, 2),
            (2, "单臂哑铃划船", 3, 10, 8.00, 3),
            (2, "哑铃弯举", 3, 10, 6.00, 4),
            (3, "杠铃深蹲", 4, 6, 20.00, 1),
            (3, "罗马尼亚硬拉", 3, 8, 20.00, 2),
            (3, "高脚杯深蹲", 3, 10, 8.00, 3),
            (3, "平板支撑", 3, 40, 0.00, 4),
        ],
    },
    {
        "name": "一周四练（上下肢分化）",
        "description": "适合中级训练者的四天分化训练，兼顾力量与围度。",
        "goal": "增肌",
        "experience": 2,
        "equipment": "杠铃,哑铃,自重,器械",
        "frequency": 4,
        "difficulty": 2,
        "difficulty_reason": "每周4天，部位分化更细，训练量中等偏上。",
        "items": [
            (1, "杠铃卧推", 4, 6, 25.00, 1),
            (1, "哑铃卧推", 3, 8, 10.00, 2),
            (1, "俯卧撑", 3, 12, 0.00, 3),
            (2, "引体向上", 4, 5, 0.00, 1),
            (2, "高位下拉", 3, 10, 25.00, 2),
            (2, "坐姿划船", 3, 10, 25.00, 3),
            (2, "单臂哑铃划船", 3, 10, 10.00, 4),
            (3, "哑铃肩推", 4, 6, 8.00, 1),
            (3, "哑铃侧平举", 3, 12, 4.00, 2),
            (3, "哑铃弯举", 3, 10, 6.00, 3),
            (3, "哑铃锤式弯举", 3, 10, 6.00, 4),
            (4, "杠铃深蹲", 4, 6, 25.00, 1),
            (4, "罗马尼亚硬拉", 3, 8, 25.00, 2),
            (4, "哑铃弓步蹲", 3, 10, 8.00, 3),
            (4, "平板支撑", 3, 45, 0.00, 4),
        ],
    },
    {
        "name": "一周五练（部位分化）",
        "description": "适合有一定经验者的五天部位分化，训练频率较高。",
        "goal": "力量提升",
        "experience": 3,
        "equipment": "杠铃,哑铃,自重,器械",
        "frequency": 5,
        "difficulty": 3,
        "difficulty_reason": "每周5天，训练频率高，需要较好的恢复与动作基础。",
        "items": [
            (1, "杠铃卧推", 4, 5, 30.00, 1),
            (1, "哑铃卧推", 3, 8, 12.00, 2),
            (1, "俯卧撑", 3, 15, 0.00, 3),
            (2, "引体向上", 4, 5, 0.00, 1),
            (2, "高位下拉", 4, 8, 30.00, 2),
            (2, "单臂哑铃划船", 3, 10, 12.00, 3),
            (3, "杠铃深蹲", 4, 5, 30.00, 1),
            (3, "罗马尼亚硬拉", 3, 6, 30.00, 2),
            (3, "高脚杯深蹲", 3, 10, 12.00, 3),
            (3, "哑铃弓步蹲", 3, 12, 10.00, 4),
            (4, "哑铃肩推", 4, 6, 10.00, 1),
            (4, "哑铃侧平举", 4, 10, 4.00, 2),
            (5, "哑铃弯举", 3, 10, 8.00, 1),
            (5, "哑铃锤式弯举", 3, 10, 8.00, 2),
            (5, "哑铃过顶臂屈伸", 3, 10, 6.00, 3),
            (5, "平板支撑", 3, 60, 0.00, 4),
        ],
    },
]


def q(s):
    return "'" + str(s).replace("'", "''") + "'"


lines = []
lines.append("-- ============================================================")
lines.append("-- 阶段1系统动作与系统模板种子（幂等）")
lines.append("-- 兼容 MySQL 5.6.21；重复执行不会产生重复数据")
lines.append("-- 说明：系统动作 user_id=0、is_public=1；系统模板 user_id=NULL")
lines.append("-- 现有名称 1/2/3/4 的四条动作不会被删除、覆盖或修改")
lines.append("-- ============================================================")
lines.append("")

lines.append("-- 1. 系统公共动作（17 个，幂等）")
for name, cat, muscle, equip, desc, atype, wtype in ACTIONS:
    lines.append(
        "INSERT INTO t_training_action "
        "(user_id, name, category, muscle_group, equipment, description, is_public, action_type, weight_type, is_active, deleted) "
        "SELECT 0, {name}, {cat}, {muscle}, {equip}, {desc}, 1, {atype}, {wtype}, 1, 0 FROM DUAL "
        "WHERE NOT EXISTS (SELECT 1 FROM t_training_action WHERE name={name} AND user_id=0 AND is_public=1 AND deleted=0);".format(
            name=q(name), cat=q(cat), muscle=q(muscle), equip=q(equip), desc=q(desc), atype=atype, wtype=wtype
        )
    )
lines.append("")

lines.append("-- 2. 系统预设模板（3 套，幂等）")
for t in TEMPLATES:
    lines.append(
        "INSERT INTO t_training_template "
        "(user_id, template_type, name, description, training_goal, experience_level, equipment, weekly_frequency, difficulty, difficulty_reason, source_template_id, is_system, deleted) "
        "SELECT NULL, 1, {name}, {desc}, {goal}, {exp}, {equip}, {freq}, {diff}, {reason}, NULL, 1, 0 FROM DUAL "
        "WHERE NOT EXISTS (SELECT 1 FROM t_training_template WHERE name={name} AND template_type=1 AND deleted=0);".format(
            name=q(t["name"]), desc=q(t["description"]), goal=q(t["goal"]), exp=t["experience"],
            equip=q(t["equipment"]), freq=t["frequency"], diff=t["difficulty"], reason=q(t["difficulty_reason"])
        )
    )
lines.append("")

lines.append("-- 3. 系统模板动作明细（幂等，动作按真实 action_id 关联）")
for t in TEMPLATES:
    for day, action, sets, reps, weight, sort in t["items"]:
        lines.append(
            "INSERT INTO t_training_template_item "
            "(template_id, action_id, action_name_snapshot, training_day, planned_sets, planned_reps, planned_weight, sort_order, combo_type, rest_seconds, deleted) "
            "SELECT t.id, a.id, {action}, {day}, {sets}, {reps}, {weight}, {sort}, 0, 0, 0 "
            "FROM t_training_template t JOIN t_training_action a "
            "ON a.name={action} AND a.user_id=0 AND a.is_public=1 AND a.deleted=0 "
            "WHERE t.name={tname} AND t.template_type=1 AND t.deleted=0 "
            "AND NOT EXISTS (SELECT 1 FROM t_training_template_item i "
            "WHERE i.template_id=t.id AND i.action_id=a.id AND i.training_day={day} AND i.deleted=0);".format(
                action=q(action), day=day, sets=sets, reps=reps, weight=("%.2f" % weight), sort=sort, tname=q(t["name"])
            )
        )
lines.append("")
lines.append("-- 验证：")
lines.append("-- SELECT COUNT(*) FROM t_training_action WHERE user_id=0 AND is_public=1 AND deleted=0; -- 17")
lines.append("-- SELECT COUNT(*) FROM t_training_template WHERE template_type=1 AND deleted=0; -- 3")
lines.append("-- SELECT t.name, COUNT(i.id) FROM t_training_template t LEFT JOIN t_training_template_item i ON i.template_id=t.id AND i.deleted=0 WHERE t.template_type=1 AND t.deleted=0 GROUP BY t.id;")
lines.append("")

with open(r"D:\software\毕业设计\backend\src\main\resources\db\migration\V4_1__seed_system_actions_templates.sql", "w", encoding="utf-8", newline="\n") as f:
    f.write("\n".join(lines))
print("generated", len(lines), "lines")
