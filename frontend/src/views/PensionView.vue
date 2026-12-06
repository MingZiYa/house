<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />

    <el-card v-if="upcoming60.length" class="warn-card mb">
      <el-alert :title="warnTitle" type="warning" show-icon :closable="false" />
      <el-table :data="upcoming60" border size="small" style="margin-top: 10px" max-height="300">
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="groupName" label="组别" width="100" />
        <el-table-column prop="phone" label="联系电话" width="130" />
        <el-table-column prop="birthDate" label="出生日期" width="120" />
        <el-table-column label="当前年龄" width="100">
          <template #default="{ row }"><strong>{{ row.currentAge }}</strong> 岁</template>
        </el-table-column>
        <el-table-column prop="turn60Month" label="满60月份" width="110" />
        <el-table-column label="状态" width="160">
          <template #default="{ row }">
            <div class="cell-inline">
              <el-tag :type="monthTag(row).type" size="small">{{ monthTag(row).text }}</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="缴费年限" width="160">
          <template #default="{ row }">
            <div class="cell-inline">
              <el-tag :type="row.meetRequirement ? 'success' : 'danger'" size="small">
                {{ row.paidYears }} / {{ row.requiredYears }} 年
              </el-tag>
              <span v-if="!row.meetRequirement" class="short-tip">需补缴 {{ row.shortfallYears }} 年</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="手工核查" width="140">
          <template #default="{ row }">
            <div class="cell-inline">
              <el-tag v-if="needVerify(row)" :type="verifyInfo(row).type" size="small">{{ verifyInfo(row).text }}</el-tag>
              <span v-else class="na">无需核查</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <div class="cell-inline">
              <el-tag v-if="!isResident(row)" type="info" size="small">职工参保</el-tag>
              <el-button v-if="row.recId == null" link type="primary" @click="goInsertFor(row)">去新增参保</el-button>
              <el-button v-else-if="row.curStatus === '待遇申领'" link type="success" @click="openPayout(pickRec(row))">发放</el-button>
              <el-button v-else-if="needVerify(row)" link type="warning" @click="openVerify(pickRec(row), row)">核查并申领</el-button>
              <el-button v-else link type="info" disabled>{{ verifyLockText(row) }}</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.year" placeholder="参保年度" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="y in YEARS" :key="y" :label="y" :value="y" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.type" placeholder="养老类型" clearable style="width:170px" @change="scheduleSearch">
              <el-option v-for="o in TYPES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="参保状态" clearable style="width:140px" @change="scheduleSearch">
              <el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.verifyOutside" placeholder="外地参保核查" clearable style="width:150px" @change="scheduleSearch">
              <el-option v-for="o in VERIFY_OUTSIDE_OPTIONS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.verifyCard" placeholder="社保卡核查" clearable style="width:150px" @change="scheduleSearch">
              <el-option v-for="o in VERIFY_CARD_OPTIONS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增养老</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出</el-button>
          <el-button :icon="Document" v-perm="'sys:template'" @click="onTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls"><el-button :icon="Upload">导入</el-button></el-upload>
          <el-button :icon="Refresh" v-perm="'sys:recalc'" @click="doRecalc">待遇标签对账</el-button>
          <el-button type="warning" :icon="TrendCharts" v-perm="'biz:adjust'" @click="openAdjust">基础金调标</el-button>
        </div>
      </div>
    </el-card>

    <StatBar :items="statItems" @item-click="onClickStat" />

    <el-card>
      <el-skeleton v-if="loading && !rows.length" :rows="6" animated class="tbl-skeleton" />
      <el-table v-else class="center-table" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 220px)" @sort-change="onSortChange">
        <el-table-column type="index" label="序号" width="70" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="householdName" label="姓名" width="90" />
        <el-table-column prop="groupName" label="组别" width="90" sortable="custom" />
        <el-table-column prop="insuranceYear" label="参保年度" width="110" />
        <el-table-column prop="insuranceType" label="养老类型" min-width="120" />
        <el-table-column prop="insuranceStatus" label="参保状态" width="110" />
        <el-table-column label="手工核查" width="150">
          <template #default="{ row }">
            <div class="cell-inline">
              <template v-if="needVerify(row)">
                <el-tag :type="verifyInfo(row).type" size="small">{{ verifyInfo(row).text }}</el-tag>
                <el-button link type="primary" size="small" @click="openVerify(row)">标记</el-button>
              </template>
              <span v-else class="na">无需核查</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="basicAmount" label="基本金额" width="100" sortable="custom" />
        <el-table-column prop="personalAmount" label="个人金额" width="100" sortable="custom" />
        <el-table-column prop="monthlyAmount" label="月待遇" width="100" sortable="custom" />
        <el-table-column label="个人账户" width="120">
          <template #default="{ row }">
            <el-tooltip v-if="row.accountPrincipal != null || row.accountInterest != null"
              :content="`本金 ${row.accountPrincipal ?? 0} + 利息 ${row.accountInterest ?? 0}`" placement="top">
              <span>{{ row.personalAccount ?? 0 }}</span>
            </el-tooltip>
            <span v-else :class="{ na: !row.personalAccount }">{{ row.personalAccount ?? '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="标准生效月" width="110">
          <template #default="{ row }">
            <span :class="{ na: !row.basicEffectiveMonth }">{{ row.basicEffectiveMonth || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-tag v-if="!isResident(row)" type="info" size="small">职工参保·不走本发放流程</el-tag>
              <el-button v-if="isResident(row) && row.insuranceStatus === '待遇申领'" link type="success" @click="openPayout(row)">发放</el-button>
              <el-button v-else-if="isResident(row) && needVerify(row)" link type="warning" @click="openVerify(row)">核查并申领</el-button>
              <el-button v-else-if="isResident(row)" link type="info" disabled>{{ verifyLockText(row) }}</el-button>
              <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" v-perm="'biz:del'" @click="del(row)">删除</el-button>
              <el-dropdown trigger="click" @command="(cmd) => markExcluded(row, cmd)">
                <el-button link type="info">手工标记<span class="caret">▾</span></el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="basic">核定基本金额 / 生效月</el-dropdown-item>
                    <el-dropdown-item command="外地已领" divided>外地已领</el-dropdown-item>
                    <el-dropdown-item command="异地领取">异地领取</el-dropdown-item>
                    <el-dropdown-item command="职工待遇">职工待遇</el-dropdown-item>
                    <el-dropdown-item command="暂停待遇" divided>暂停待遇</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50,100]" @current-change="reload" @size-change="reload" />
    </el-card>

    <el-dialog v-model="formVisible" :title="form.idCardLocked ? '编辑养老保险' : '新增养老保险'" width="720px">
      <el-form :model="form" label-width="110px">
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="身份证号" required>
            <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked" style="max-width: 280px"
                         :guard="!form.idCardLocked" guard-label="养老参保" @dead="formVisible = false" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保年度">
            <el-select v-model="form.insuranceYear" filterable allow-create><el-option v-for="y in YEARS" :key="y" :label="y" :value="y" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保类型">
            <el-select v-model="form.insuranceType" placeholder="未选择时默认城乡居民养老保险">
              <el-option v-for="o in TYPES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保状态">
            <el-select v-model="form.insuranceStatus" placeholder="待遇需先申领再发放">
              <el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="社保卡号"><el-input v-model="form.insuranceNo" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="领取开始日期">
            <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="缴费年限">
            <el-input-number v-model="form.paymentYears" :min="0" :max="60" :precision="0" style="width:100%" />
            <div class="pay-tip">本年度缴的年限（一般填 1），多年度记录在到龄预警里自动累加</div>
          </el-form-item></el-col>
        </el-row>

        <el-divider content-position="left">金额（月待遇 = 基本 + 个人，后端自动算）</el-divider>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="基本金额"><el-input-number v-model="form.basicAmount" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="个人金额"><el-input-number v-model="form.personalAmount" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="月待遇金额"><el-input :model-value="monthlyPreview" disabled /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="账户本金"><el-input-number v-model="form.accountPrincipal" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="账户利息"><el-input-number v-model="form.accountInterest" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="账户余额">
            <el-input :model-value="accountPreview || form.personalAccount" disabled />
          </el-form-item></el-col>
        </el-row>

        <el-divider content-position="left">其他</el-divider>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="参保单位"><el-input v-model="form.insuranceCompany" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="政府补贴金额"><el-input-number v-model="form.subsidyAmount" :min="0" /></el-form-item></el-col>
          <el-col v-if="showMedicalSync" :span="24">
            <el-form-item label="职工待遇享受医保">
              <el-radio-group v-model="form.hasMedical">
                <el-radio :value="1">是</el-radio>
                <el-radio :value="0">否</el-radio>
              </el-radio-group>
              <el-button v-if="form.hasMedical === 1" link type="primary" :icon="Refresh" :disabled="!form.idCard"
                         v-perm="'biz:edit'" @click="doSyncMedical">同步医保</el-button>
              <div v-if="form.hasMedical === 1" class="pay-tip">
                点「同步医保」按当前业务年度写入/恢复「职工医保·正常参保」；当年若已正常参加其他险种将提示人工处理，不自动改。
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="24"><el-form-item label="参保地址"><el-input v-model="form.insuranceAddress" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <!-- 申领前置手工核查 -->
    <el-dialog v-model="verifyVisible" title="待遇申领手工核查" width="640px">
      <el-alert type="info" show-icon :closable="false"
        title="申领须同时满足：满60当月 + 缴满最低年限 + 外地未参保 + 社保卡正常；后两项由经办人手工标记。" />
      <el-descriptions :column="2" border size="small" style="margin-top:12px">
        <el-descriptions-item label="居民">{{ verifyRow.name || verifyRow.householdName || '' }}</el-descriptions-item>
        <el-descriptions-item label="参保年度">{{ verifyRow.insuranceYear || verifyRow.turn60Month || '' }}</el-descriptions-item>
        <el-descriptions-item label="到龄判定">
          <el-tag :type="Number(verifyRow.monthsLater) <= 0 ? 'success' : 'warning'" size="small">
            {{ verifyRow.monthsLater == null ? '未知' : (Number(verifyRow.monthsLater) <= 0 ? '已到龄' : verifyRow.turn60Month + ' 满60') }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="缴费年限">
          <el-tag :type="verifyRow.meetRequirement === false ? 'danger' : 'success'" size="small">
            {{ verifyRow.paidYears ?? '-' }} / {{ verifyRow.requiredYears ?? '-' }} 年
          </el-tag>
        </el-descriptions-item>
      </el-descriptions>

      <el-form label-width="150px" style="margin-top:16px">
        <el-form-item label="外地参保情况" required>
          <el-radio-group v-model="verifyForm.verifyOutside">
            <el-radio value="未参保">未在外地参保</el-radio>
            <el-radio value="已参保">已在外地参保/领取</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="社保卡状态" required>
          <el-radio-group v-model="verifyForm.verifyCard">
            <el-radio value="正常">正常</el-radio>
            <el-radio value="异常">异常（冻结/挂失）</el-radio>
            <el-radio value="未办理">未办理</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="verifyVisible = false">取消</el-button>
        <el-button @click="saveVerify(false)">仅保存标记</el-button>
        <el-button type="primary" @click="saveVerify(true)">保存并提交申领</el-button>
      </template>
    </el-dialog>

    <!-- 待遇发放核定：基本 + 个人金额必填 -->
    <el-dialog v-model="payVisible" title="待遇发放核定" width="620px">
      <el-alert type="warning" show-icon :closable="false"
        title="发放后该居民开始享受待遇。基本金额、个人金额均必填，月待遇由后端按「基本 + 个人」强制重算。" />
      <el-descriptions :column="2" border size="small" style="margin-top:12px">
        <el-descriptions-item label="居民">{{ payRow.name || payRow.householdName || '' }}</el-descriptions-item>
        <el-descriptions-item label="身份证号">{{ payRow.idCard }}</el-descriptions-item>
      </el-descriptions>

      <el-form label-width="130px" style="margin-top:16px">
        <el-form-item label="基本金额" required>
          <el-input-number v-model="payForm.basicAmount" :min="0" :precision="2" @change="applyLookup" />
          <div class="pay-tip">当前基础养老金标准 {{ BASIC_STANDARD }} 元；若已调标请按新标准录入</div>
        </el-form-item>
        <el-form-item label="月发放总额">
          <el-input-number v-model="payLookup" :min="0" :precision="2" @change="applyLookup" />
          <div class="pay-tip">从社保系统查到的「月发放金额」：填写后自动反算个人金额 = 月发放总额 − 基本金额</div>
        </el-form-item>
        <el-form-item label="个人金额" required>
          <el-input-number v-model="payForm.personalAmount" :min="0" :precision="2" />
          <el-button link type="primary" @click="applyLookup">按总额反算</el-button>
          <el-button link type="primary" @click="applySuggest">按余额 ÷ {{ PERSONAL_DIVISOR }} 重算</el-button>
          <div class="pay-tip">建议值 {{ paySuggest }} 元（账户余额 ÷ {{ PERSONAL_DIVISOR }}）；与社保系统核对不一致时以系统总额为准</div>
        </el-form-item>
        <el-form-item label="账户本金">
          <el-input-number v-model="payForm.accountPrincipal" :min="0" :precision="2" />
          <div class="pay-tip">历年个人缴费 + 政府补贴 + 集体补助入账部分</div>
        </el-form-item>
        <el-form-item label="账户利息">
          <el-input-number v-model="payForm.accountInterest" :min="0" :precision="2" />
          <div class="pay-tip">账户储存额累计利息，无则填 0</div>
        </el-form-item>
        <el-form-item label="账户余额"><el-input :model-value="payAccount" disabled style="width:160px" /></el-form-item>
        <el-form-item label="月待遇合计"><el-input :model-value="payMonthly" disabled style="width:160px" /></el-form-item>
        <el-form-item label="待遇起始月"><el-input :model-value="payStartMonth" disabled style="width:160px" /></el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="payVisible = false">取消</el-button>
        <el-button type="success" @click="confirmPayout">确认发放</el-button>
      </template>
    </el-dialog>

    <!-- 基础养老金调标：批量更新已领取人员基本金额 -->
    <el-dialog v-model="adjustVisible" title="基础养老金调标" width="680px">
      <el-alert type="info" show-icon :closable="false"
        title="仅更新已领取人员（待遇人员/已退休）的基本金额，个人金额保持不变；默认每人只改最新年度那一条记录。" />
      <el-form label-width="130px" style="margin-top:14px">
        <el-form-item label="新标准金额" required>
          <el-input-number v-model="adjustForm.basicAmount" :min="1" :precision="2" @change="previewAdjust" />
          <div class="pay-tip">现标准 {{ BASIC_STANDARD }} 元，此处填调整后的新标准（如 211）</div>
        </el-form-item>
        <el-form-item label="生效年月">
          <el-date-picker v-model="adjustForm.effectiveMonth" type="month" value-format="YYYY-MM"
            placeholder="默认次年 1 月" style="width:180px" />
        </el-form-item>
        <el-form-item label="限组别">
          <el-select v-model="adjustForm.group" clearable placeholder="全部组别" style="width:180px">
            <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
          </el-select>
        </el-form-item>
        <el-form-item label="含全部年度">
          <el-switch v-model="adjustForm.allYears" @change="previewAdjust" />
        </el-form-item>
      </el-form>

      <el-alert v-if="adjustForm.allYears" type="error" show-icon :closable="false"
        title="已勾选「含全部年度」：历史年度的基本金额会被一并覆盖，将破坏历史台账口径，通常不应勾选。" />

      <el-descriptions v-if="adjustResult" :column="2" border size="small" style="margin-top:12px">
        <el-descriptions-item label="影响人数">{{ adjustResult.affectedPersons ?? 0 }} 人</el-descriptions-item>
        <el-descriptions-item label="影响记录">{{ adjustResult.affectedRows ?? 0 }} 条</el-descriptions-item>
        <el-descriptions-item label="调标前月待遇">{{ adjustResult.beforeMonthly ?? 0 }} 元/月</el-descriptions-item>
        <el-descriptions-item label="调标后月待遇">{{ adjustResult.afterMonthly ?? 0 }} 元/月</el-descriptions-item>
        <el-descriptions-item label="月增支出" :span="2">
          {{ adjustResult.monthlyDelta ?? 0 }} 元/月，年化约 {{ (Number(adjustResult.monthlyDelta || 0) * 12).toFixed(2) }} 元
        </el-descriptions-item>
      </el-descriptions>

      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button @click="previewAdjust">重新预览</el-button>
        <el-button type="primary" :disabled="!adjustResult || Number(adjustResult.affectedRows) === 0" @click="doAdjust">
          确认执行调标
        </el-button>
      </template>
    </el-dialog>

    <!-- 手工核定：逐条标记基本金额 + 标准生效月 -->
    <el-dialog v-model="markVisible" title="手工核定基本金额" width="560px">
      <el-alert type="info" show-icon :closable="false"
        title="用于高龄加发、转入按其他标准、调标漏网、暂停待遇恢复等批量调标覆盖不到的个别人；个人金额保持不变。" />
      <el-descriptions :column="2" border size="small" style="margin-top:12px">
        <el-descriptions-item label="居民">{{ markRow.householdName || markRow.name || '' }}</el-descriptions-item>
        <el-descriptions-item label="参保年度">{{ markRow.insuranceYear }}</el-descriptions-item>
        <el-descriptions-item label="现基本金额">{{ markRow.basicAmount ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="个人金额">{{ markRow.personalAmount ?? 0 }}</el-descriptions-item>
        <el-descriptions-item label="现适用标准月">{{ markRow.basicEffectiveMonth || '—' }}</el-descriptions-item>
        <el-descriptions-item label="现月待遇">{{ markRow.monthlyAmount ?? 0 }}</el-descriptions-item>
      </el-descriptions>

      <el-form label-width="130px" style="margin-top:16px">
        <el-form-item label="新基本金额" required>
          <el-input-number v-model="markForm.basicAmount" :min="1" :precision="2" />
          <div class="pay-tip">现行标准 {{ BASIC_STANDARD }} 元；加发人员按本地政策填（如 80 岁以上 {{ BASIC_STANDARD + 10 }}）</div>
        </el-form-item>
        <el-form-item label="标准适用月" required>
          <el-date-picker v-model="markForm.effectiveMonth" type="month" value-format="YYYY-MM" style="width:180px" />
        </el-form-item>
        <el-form-item label="核后月待遇"><el-input :model-value="markMonthly" disabled style="width:160px" /></el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="markVisible = false">取消</el-button>
        <el-button type="primary" @click="saveMarkBasic">保存核定</el-button>
      </template>
    </el-dialog>
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/pension'
import { getOptions } from '../api/household'
import { download } from '../api/http'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import IdCardInput from '../components/IdCardInput.vue'
import StatBar from '../components/StatBar.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'

/** 养老类型：与库中数据、静态页保持一致的全称；空值后端兜底为城乡居民养老保险 */
const TYPES = ['城镇职工养老保险', '城乡居民养老保险']
const TYPE_RESIDENT = '城乡居民养老保险'
/** 流程顺序：正常缴费 → 待遇申领（不享受）→ 待遇人员（发放后享受） */
const STATUSES = ['正常缴费', '待遇申领', '待遇人员', '暂停缴费', '暂停待遇', '外地已领', '异地领取', '职工待遇']
/** 核查筛选项：末位「未核查」由后端归一为空值口径（NULL 与空串合并） */
const VERIFY_OUTSIDE_OPTIONS = ['未参保', '已参保', '未核查']
const VERIFY_CARD_OPTIONS = ['正常', '异常', '未办理', '未核查']
const YEARS = ['2025', '2026', '2027', '2028']
/** 当前基础养老金标准（仅用于发放弹窗默认值；实际标准以库中数据 + 调标功能为准） */
const BASIC_STANDARD = 201
/** 60 岁领取城乡居民养老待遇的国标计发月数（与后端 PERSONAL_DIVISOR 一致） */
const PERSONAL_DIVISOR = 139
/** 本村台账默认口径：参保单位、参保地址（与后端 DEFAULT_COMPANY/DEFAULT_ADDRESS 一致） */
const DEFAULT_COMPANY = '溪尾村'
const DEFAULT_ADDRESS = '湖南省郴州市永兴县'

/** 当前年月 yyyy-MM */
function nowMonth() {
  const n = new Date()
  return `${n.getFullYear()}-${String(n.getMonth() + 1).padStart(2, '0')}`
}
/** 次年 1 月 yyyy-MM：政策调标通常自次年 1 月起执行 */
function nextYearJanuary() {
  return `${new Date().getFullYear() + 1}-01`
}

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', year: '', type: '', status: '', group: '', verifyOutside: '', verifyCard: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: '养老记录',  value: summary.value.count,        icon: '🗂️', unit: '条' },
  { label: '待遇申领',  value: summary.value.applyCount,   icon: '📝', unit: '条',
    filter: '待遇申领', hint: '点击筛选：已申领待发放，尚未享受待遇' },
  { label: '待遇人员',  value: summary.value.activeCount,  icon: '👴', unit: '人',
    filter: '待遇人员', hint: '点击筛选：已完成发放、正在领取城乡居民养老待遇' },
  { label: '外地已领',  value: summary.value.waiDiCount,   icon: '📍', unit: '人',
    filter: '外地已领', hint: '点击筛选：已在其他区县领取（旧口径）' },
  { label: '异地领取',  value: summary.value.yiDiCount,   icon: '🌏', unit: '人',
    filter: '异地领取', hint: '点击筛选：在异地领取' },
  { label: '职工待遇',  value: summary.value.zhiGongCount, icon: '🏭', unit: '人',
    filter: '职工待遇', hint: '点击筛选：领取职工养老保险待遇' },
  { label: '待核查',    value: summary.value.uncheckedCount, icon: '🖊️', unit: '条',
    hint: '仍在申领链路上、外地参保或社保卡未手工标记的记录（已领取人员不计入）' },
  { label: '月待遇合计', value: summary.value.monthlyTotal, icon: '💵', unit: '元' }
])
function onClickStat(it) {
  query.status = (query.status === it.filter) ? '' : it.filter
  query.page = 1
  reload()
}

const formVisible = ref(false)
const blank = () => ({ idCard: '', idCardLocked: false, insuranceYear: '', insuranceType: TYPE_RESIDENT, insuranceStatus: '正常缴费', insuranceNo: '', startDate: '', basicAmount: null, personalAmount: null, accountPrincipal: null, accountInterest: null, personalAccount: null, paymentAmount: null, paymentYears: null, totalPayment: null, receiveYears: null, basePayment: null, insuranceCompany: DEFAULT_COMPANY, subsidyAmount: null, isPoverty: '', isLowIncome: '', insuranceAddress: DEFAULT_ADDRESS, hasMedical: 0, remark: '' })
const form = reactive(blank())

// 仅城镇职工 / 职工待遇人员才需要登记医保同步；其余（城乡居民正常缴费等）不显示该开关
const showMedicalSync = computed(() =>
  String(form.insuranceType || '').includes('职工') || String(form.insuranceStatus || '').trim() === '职工待遇')
// 账户余额 = 本金 + 个人（与后端 recomputePersonalAccount 等式一致；实际以后端为准）
const accountPreview = computed(() => {
  const p = form.accountPrincipal, i = form.accountInterest
  if (p == null && i == null) return ''
  return ((p || 0) + (i || 0)).toFixed(2)
})
// 前端预览 = 基本 + 个人（与后端 recomputeMonthlyAmount 等式一致；实际以后端为准）
const monthlyPreview = computed(() => {
  const b = form.basicAmount, s = form.personalAmount
  if (b == null && s == null) return ''
  return (b || 0) + (s || 0)
})

async function reload() {
  loading.value = true
  try {
    const res = await api.searchPension({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } catch {
    rows.value = []; total.value = 0
  } finally { loading.value = false }
  loadUpcoming60()
}

// 养老待遇 60 岁申领预警（按月判定）
const upcoming60 = ref([])
const warnWindow = ref({})
async function loadUpcoming60() {
  try {
    const res = await api.getUpcoming60()
    upcoming60.value = (res && res.list) ? res.list : []
    warnWindow.value = (res && res.window) ? res.window : {}
  } catch { upcoming60.value = []; warnWindow.value = {} }
}
/** 月差 → 标签；后端未重启/字段缺失时兜底，避免渲染出 undefined */
function monthTag(row) {
  const m = Number(row.monthsLater)
  if (!Number.isFinite(m)) return { type: 'info', text: '按月待判定' }
  if (m < 0) return { type: 'danger', text: `超期未办 ${-m} 个月` }
  if (m === 0) return { type: 'danger', text: '本月应申领' }
  return { type: 'warning', text: `${m} 个月后满60` }
}
const overdue60   = computed(() => upcoming60.value.filter(r => Number(r.monthsLater) < 0).length)
const thisMonth60 = computed(() => upcoming60.value.filter(r => Number(r.monthsLater) === 0).length)
const future60    = computed(() => upcoming60.value.filter(r => Number(r.monthsLater) > 0).length)
const warnTitle = computed(() => {
  const parts = []
  if (overdue60.value)   parts.push(`${overdue60.value} 位超期未办（满 60 月份已过）`)
  if (thisMonth60.value) parts.push(`${thisMonth60.value} 位本月应申领`)
  if (future60.value)    parts.push(`${future60.value} 位未来 ${warnWindow.value.horizonMonths ?? 2} 个月内将满 60 岁`)
  const win = warnWindow.value.startMonth
    ? `（预警窗口 ${warnWindow.value.startMonth} ~ ${warnWindow.value.endMonth}，按月判定）`
    : '（按月判定）'
  return parts.join('，') + win
})

/** 需手工核查的状态白名单：仅此三类仍在「申领→发放」链路上；已在领取或已停发的不再核查 */
const VERIFY_REQUIRED_STATUS = ['正常缴费', '待遇申领', '暂停缴费', '']
function needVerify(row) {
  const s = String(row.insuranceStatus ?? row.curStatus ?? '').trim()
  return VERIFY_REQUIRED_STATUS.includes(s)
}
/** 已领取/已停发人员的只读文案，避免出现无意义的核查入口 */
function verifyLockText(row) {
  const s = String(row.insuranceStatus ?? row.curStatus ?? '').trim()
  if (s === '待遇人员') return '已发放'
  if (s === '外地已领' || s === '异地领取') return '已在外地领取'
  if (s === '职工待遇') return '已领职工待遇'
  if (s === '暂停待遇') return '待遇已暂停'
  return s || '未知状态'
}

/** 城乡居民养老到 60 岁「当月」方可申领：未到当月按满60月份预填，本月/超期按当前月预填 */
function applyStartMonth(row) {
  if (row.monthsLater > 0 && row.turn60Month) return row.turn60Month
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

/** 手工核查标记 → 前端标签；未标记即「待核查」，申领按钮会引导先标记 */
function verifyInfo(row) {
  const o = row.verifyOutside, c = row.verifyCard
  if (!o || !c) return { type: 'info', text: '待核查' }
  if (o === '未参保' && c === '正常') return { type: 'success', text: '核查通过' }
  return { type: 'danger', text: `不符：${o}/${c}` }
}

const verifyVisible = ref(false)
const verifyRow = ref({})
const verifyForm = reactive({ verifyOutside: '', verifyCard: '' })

/** 预警行没有主键，取台账最新一条（recId）；主表行直接传 row */
function pickRec(row) {
  if (row.id != null) return row
  return { ...row, id: row.recId, insuranceYear: row.turn60Month, insuranceStatus: row.curStatus }
}

async function openVerify(row) {
  if (!needVerify(row)) {
    ElMessage.info(`${row.householdName || row.name || ''} ${verifyLockText(row)}，无需手工核查`)
    return
  }
  if (row.id == null) { ElMessage.warning('缺少记录 ID，请刷新后重试'); return }
  verifyRow.value = row
  verifyForm.verifyOutside = row.verifyOutside || ''
  verifyForm.verifyCard = row.verifyCard || ''
  verifyVisible.value = true
  // 主表行没有到龄/年限字段（只有 60 岁预警表带）：补拉申领校验数据
  if (row.monthsLater == null) {
    try {
      const res = await api.applyCheckPension(row.id)
      if (res && res.data) verifyRow.value = { ...row, ...res.data }
    } catch { /* 拦截器已提示；弹窗先照常展示已有字段 */ }
  }
}

async function saveVerify(thenApply) {
  if (!verifyForm.verifyOutside || !verifyForm.verifyCard) {
    ElMessage.warning('请完成「外地参保情况」与「社保卡状态」两项手工标记'); return
  }
  let msg = ''
  try {
    const res = await api.verifyPension(verifyRow.value.id, { ...verifyForm })
    msg = res.message || '核查标记已保存'
    verifyVisible.value = false
    ElMessage.success(msg)
    if (thenApply && /可提交待遇申领|核查已标记/.test(msg) && !/不符合申领条件/.test(msg)) {
      await doTransition(verifyRow.value.id, '待遇申领', verifyRow.value)
    } else {
      reload()
    }
  } catch { /* 拦截器已提示（含取值非法等原因） */ }
}

/* ========== 发放核定：录入基本金额 + 个人金额 ========== */
const payVisible = ref(false)
const payRow = ref({})
const payForm = reactive({ basicAmount: null, personalAmount: null, accountPrincipal: null, accountInterest: null })
/** 外部查得的月发放总额（社保系统口径），仅用于反算个人金额，不提交 */
const payLookup = ref(null)
const payAccount = computed(() => (Number(payForm.accountPrincipal || 0) + Number(payForm.accountInterest || 0)).toFixed(2))
const paySuggest = computed(() => (Number(payAccount.value) / PERSONAL_DIVISOR).toFixed(2))
function applySuggest() { payForm.personalAmount = Number(paySuggest.value) }
/** 个人金额 = 月发放总额 − 基本金额（保留两位；差额为负按 0 兜底） */
function applyLookup() {
  if (payLookup.value == null || payLookup.value === '') return
  const v = Number(payLookup.value) - Number(payForm.basicAmount || 0)
  payForm.personalAmount = Math.max(0, Math.round(v * 100) / 100)
}

const payMonthly = computed(() => (Number(payForm.basicAmount || 0) + Number(payForm.personalAmount || 0)).toFixed(2))
const payStartMonth = computed(() => {
  const sd = payRow.value.startDate
  return sd ? String(sd).slice(0, 7) : `${nowMonth()}（发放当月自动写入）`
})

function openPayout(row) {
  const id = row.id ?? row.recId
  if (id == null) { ElMessage.warning('缺少记录 ID，请刷新后重试'); return }
  payRow.value = { ...row, id }
  payForm.basicAmount = Number(row.basicAmount ?? BASIC_STANDARD)
  // 已有月待遇的记录，直接预填总额；个人金额仍以记录值为准，不自动覆盖
  payLookup.value = row.monthlyAmount == null ? null : Number(row.monthlyAmount)
  payForm.personalAmount = row.personalAmount == null ? 0 : Number(row.personalAmount)
  payForm.accountPrincipal = row.accountPrincipal == null ? null : Number(row.accountPrincipal)
  payForm.accountInterest = row.accountInterest == null ? null : Number(row.accountInterest)
  // 无已核定个人金额、但有账户数据时，直接按余额 ÷ 139 给出建议值
  if (row.personalAmount == null && (payForm.accountPrincipal != null || payForm.accountInterest != null)) applySuggest()
  payVisible.value = true
}

async function confirmPayout() {
  if (payForm.basicAmount == null || payForm.personalAmount == null) {
    ElMessage.warning('基本金额必填；个人金额可直接录入或填账户本金/利息后按 139 个月推导'); return
  }
  try {
    const res = await api.transitionPension(payRow.value.id, '待遇人员', { ...payForm })
    ElMessage.success(res.message || '发放成功')
    payVisible.value = false
    reload()
  } catch { /* 拦截器已提示 */ }
}

/* ========== 基础养老金调标 ========== */
const adjustVisible = ref(false)
const adjustForm = reactive({ basicAmount: BASIC_STANDARD, effectiveMonth: nextYearJanuary(), group: '', allYears: false })
const adjustResult = ref(null)

function adjustParams(preview) {
  return {
    basicAmount: adjustForm.basicAmount,
    effectiveMonth: adjustForm.effectiveMonth || nextYearJanuary(),
    group: adjustForm.group,
    allYears: adjustForm.allYears,
    preview
  }
}

function openAdjust() { adjustResult.value = null; adjustVisible.value = true; previewAdjust() }

async function previewAdjust() {
  adjustResult.value = null
  try { adjustResult.value = await api.adjustPensionBasic(adjustParams(true)) }
  catch { /* 拦截器已提示 */ }
}

async function doAdjust() {
  const r = adjustResult.value || {}
  try {
    await ElMessageBox.confirm(
      `将把 ${r.affectedPersons} 位已领取人员（${r.affectedRows} 条记录）的基本金额统一改为 ${adjustForm.basicAmount} 元，`
      + `月待遇合计增加 ${r.monthlyDelta} 元/月（生效年月 ${adjustForm.effectiveMonth}）。`
      + `范围：${r.scope}。此操作不可自动回滚，确认执行？`,
      '基础养老金调标', { type: 'warning', confirmButtonText: '确认调标', cancelButtonText: '再核对' }
    )
  } catch { return }
  try {
    const res = await api.adjustPensionBasic(adjustParams(false))
    ElMessage.success(res.message || '调标完成')
    adjustVisible.value = false
    reload()
  } catch { /* 拦截器已提示 */ }
}

/** 是否走城乡居民待遇链路：类型为空按城乡居民处理；职工参保不参与本模块的申领与发放 */
function isResident(row) {
  const t = String(row.insuranceType ?? row.pensionType ?? '').trim()
  if (!t) return true
  return !t.includes('职工')
}

/** 状态流转统一入口：后端按 id 精确更新，非法流转以 success:false + message 回传 */
async function doTransition(id, to, row) {
  // 发放需要录入金额，一律走核定弹窗，不允许裸流转
  if (to === '待遇人员') { openPayout(row || {}); return }
  if (id == null) { ElMessage.warning('缺少记录 ID，请刷新后重试'); return }
  const tip = to === '待遇申领'
    ? `确认为 ${row.name || row.householdName || ''} 提交「待遇申领」？申领阶段尚不享受待遇。`
    : null
  if (tip) { try { await ElMessageBox.confirm(tip, '流程确认', { type: 'warning' }) } catch { return } }
  try {
    const res = await api.transitionPension(id, to)
    ElMessage.success(res.message || '操作成功')
    reload()
  } catch { /* 拦截器已提示（含年限/到龄等校验失败原因） */ }
}

/** 预警行尚无养老台账：跳新增并预填类型/年度 */
function goInsertFor(row) {
  openInsert()
  form.idCard = row.idCard
  form.insuranceType = TYPE_RESIDENT
  form.insuranceStatus = '正常缴费'
  ElMessage.info(`已预填 ${row.name}，保存缴费记录后再提交待遇申领`)
}

function goApply60(row) {
  if (row.recId != null) {
    doTransition(row.recId, '待遇申领', row)
    return
  }
  goInsertFor(row)
}

function reset() { Object.assign(query, { keyword: '', year: '', type: '', status: '', group: '', verifyOutside: '', verifyCard: '', sortField: '', sortOrder: '', page: 1 }); reload() }
function onSortChange({ prop, order }) {
  query.sortField = order ? prop : ''
  query.sortOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : ''
  query.page = 1
  reload()
}
function onExport() {
  download('/api/pension/export', {
    keyword: query.keyword, year: query.year, type: query.type, status: query.status, group: query.group,
    verifyOutside: query.verifyOutside, verifyCard: query.verifyCard
  })
}
function onTemplate() { download('/api/pension/template') }

function openInsert() { Object.assign(form, blank()); formVisible.value = true }
function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.idCard = row.idCard; form.idCardLocked = true
  // 存量记录这两列为空时回落到本村默认口径，避免保存后又被写成空
  if (!form.insuranceCompany) form.insuranceCompany = DEFAULT_COMPANY
  if (!form.insuranceAddress) form.insuranceAddress = DEFAULT_ADDRESS
  formVisible.value = true
}

/* ========== 手工核定（逐条标记基本金额 + 生效月） ========== */
const markVisible = ref(false)
const markRow = ref({})
const markForm = reactive({ basicAmount: null, effectiveMonth: '' })
const markMonthly = computed(() => (Number(markForm.basicAmount || 0) + Number(markRow.value.personalAmount || 0)).toFixed(2))

function openMarkBasic(row) {
  if (row.id == null) { ElMessage.warning('缺少记录 ID，请刷新后重试'); return }
  if (!['待遇人员', '已退休', '待遇申领'].includes(String(row.insuranceStatus || '').trim())) {
    ElMessage.warning(`${row.householdName || ''} 当前状态为「${row.insuranceStatus || '空'}」，仅待遇申领/待遇人员可核定基本金额`)
    return
  }
  markRow.value = row
  markForm.basicAmount = row.basicAmount == null ? BASIC_STANDARD : Number(row.basicAmount)
  markForm.effectiveMonth = row.basicEffectiveMonth || nowMonth()
  markVisible.value = true
}

async function saveMarkBasic() {
  if (!markForm.basicAmount || !markForm.effectiveMonth) {
    ElMessage.warning('新基本金额与标准适用月均必填'); return
  }
  try {
    const res = await api.markPensionBasic(markRow.value.id, { ...markForm })
    ElMessage.success(res.message || '核定完成')
    markVisible.value = false
    reload()
  } catch { /* 拦截器已提示 */ }
}

/** 手工标记下拉：basic 走金额核定弹窗，其余走状态流转（按 id 精确更新，不牵连其他年度） */
async function markExcluded(row, cmd) {
  if (cmd === 'basic') { openMarkBasic(row); return }
  try {
    await ElMessageBox.confirm(
      `确认将 ${row.householdName || row.idCard} 标记为「${cmd}」？标记后不再计入养老待遇申领预警。`,
      '手工标记', { type: 'warning', confirmButtonText: '确认标记', cancelButtonText: '取消' }
    )
  } catch { return }
  await doTransition(row.id, cmd, row)
}

async function save() {
  const payload = { ...form }
  delete payload.idCardLocked
  delete payload.monthlyAmount   // 月待遇交后端按 基本+个人 强制计算
  try {
    if (form.idCardLocked) await api.updatePension(form.idCard, payload)
    else                   await api.insertPension(payload)
    ElMessage.success('保存成功')
    formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

// 按身份证同步职工医保（幂等，无需先保存养老记录；success=false 由 http 拦截器统一弹错）
async function doSyncMedical() {
  if (!form.idCard) { ElMessage.warning('请先填写身份证号'); return }
  try {
    const res = await api.syncMedicalFromPension(form.idCard)
    if (res && res.success) ElMessage.success(res.message || '同步完成')
  } catch { /* 拦截器已提示（含冲突 / 死亡 / 当年多条） */ }
}

const del = useUndoDelete({
  label: '养老记录',
  doDelete: (row) => api.deletePension(row.idCard),
  restore: (row) => api.insertPension(row),
  reload
})

async function doImport({ file }) {
  const fd = new FormData(); fd.append('file', file)
  try {
    const res = await api.importPension(fd)
    importResult.value = res; importDialog.value = true
    reload()
  } catch { /* 拦截器已提示 */ }
}
async function doRecalc() {
  try {
    const res = await api.recalcPension(); ElMessage.success(res.message || '对账完成')
  } catch { /* 拦截器已提示 */ }
}

const route = useRoute()
const router = useRouter()
const activeKw = ref('')
const importDialog = ref(false), importResult = ref(null)
function applyKw() {
  const kw = route.query.kw ? String(route.query.kw) : ''
  query.keyword = kw; activeKw.value = kw; reload()
}
function clearKw() {
  activeKw.value = ''; query.keyword = ''
  router.replace({ query: {} }); reload()
}
onMounted(() => { applyKw(); getOptions().then((o) => { groups.value = o.groups || [] }).catch(() => {}) })
watch(() => route.query.kw, applyKw)

</script>

<style scoped>
.mb { margin-bottom: 12px; } .pager { margin-top: 12px; justify-content: flex-end; }
.center-table :deep(.el-table__cell) { text-align: center; }
.warn-card { background: #fef3c7; }
.short-tip { margin-left: 6px; color: #b91c1c; font-size: 12px; }
/* slot 单根容器：消除 Fragment 锚点，避免 nextSibling 崩溃 */
.cell-inline { display: flex; align-items: center; justify-content: center; flex-wrap: wrap; gap: 2px; }
.row-actions { display: flex; align-items: center; justify-content: center; flex-wrap: wrap; }
.caret { margin-left: 4px; font-size: 12px; }
.na { color: #94a3b8; font-size: 12px; }
.pay-tip { margin-left: 10px; color: #64748b; font-size: 12px; line-height: 1.4; }
</style>