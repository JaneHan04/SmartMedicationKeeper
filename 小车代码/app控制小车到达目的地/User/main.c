#include "stm32f10x.h"                  // Device header
#include "Delay.h"
#include "Motor.h"
#include "Usart.h"
#include "LED.h"
#include "String.h"
#include "ESP8266.h"
#include "Key.h"

/* 运动参数定义 */
#define CAR_SPEED           150   // 小车运动速度(降低防烧板)
#define RAMP_STEP           20    // 软启动每步增量
#define RAMP_DELAY_MS       15    // 软启动每步延时(ms)
#define FORWARD_TIME_2S     2000
#define FORWARD_TIME_1S     1000
#define BACKWARD_TIME_1S    1000
#define BACKWARD_TIME_2S    2000
#define TURN_90_TIME_MS     1500
#define STOP_GAP_MS         500

uint8_t KeyNum, RxData;

/* 软停止：从当前速度平滑降至0，防止反电动势击穿核心板 */
void Soft_Stop(void)
{
	int16_t sp;
	/* 逐步降低PWM到0，分散反电动势 */
	for (sp = CAR_SPEED - RAMP_STEP; sp > 0; sp -= RAMP_STEP)
	{
		Motor1_SetSpeed(1, 0); Motor2_SetSpeed(1, 0);
		Motor3_SetSpeed(1, 0); Motor4_SetSpeed(1, 0);
		Delay_ms(2);
		Motor1_SetSpeed(1, (uint16_t)sp); Motor2_SetSpeed(1, (uint16_t)sp);
		Motor3_SetSpeed(1, (uint16_t)sp); Motor4_SetSpeed(1, (uint16_t)sp);
		Delay_ms(RAMP_DELAY_MS / 2);
	}
	Motor1_SetSpeed(1,0); Motor2_SetSpeed(1,0);
	Motor3_SetSpeed(1,0); Motor4_SetSpeed(1,0);
}

/* 软启动：从0平滑升至目标速度 */
void Soft_Forward(uint16_t target)
{
	uint16_t sp;
	for (sp = RAMP_STEP; sp < target; sp += RAMP_STEP)
	{
		Motor1_SetSpeed(1, sp); Motor2_SetSpeed(1, sp);
		Motor3_SetSpeed(1, sp); Motor4_SetSpeed(1, sp);
		Delay_ms(RAMP_DELAY_MS);
	}
	Car_Forward(target);
}

void Soft_Backward(uint16_t target)
{
	uint16_t sp;
	for (sp = RAMP_STEP; sp < target; sp += RAMP_STEP)
	{
		Motor1_SetSpeed(0, sp); Motor2_SetSpeed(0, sp);
		Motor3_SetSpeed(0, sp); Motor4_SetSpeed(0, sp);
		Delay_ms(RAMP_DELAY_MS);
	}
	Car_Backward(target);
}

void Soft_TurnLeft(uint16_t target)
{
	uint16_t sp;
	for (sp = RAMP_STEP; sp < target; sp += RAMP_STEP)
	{
		Motor1_SetSpeed(0, sp); Motor2_SetSpeed(1, sp);
		Motor3_SetSpeed(1, sp); Motor4_SetSpeed(0, sp);
		Delay_ms(RAMP_DELAY_MS);
	}
	Car_TurnLeft(target);
}

void Soft_TurnRight(uint16_t target)
{
	uint16_t sp;
	for (sp = RAMP_STEP; sp < target; sp += RAMP_STEP)
	{
		Motor1_SetSpeed(1, sp); Motor2_SetSpeed(0, sp);
		Motor3_SetSpeed(0, sp); Motor4_SetSpeed(1, sp);
		Delay_ms(RAMP_DELAY_MS);
	}
	Car_TurnRight(target);
}

/* ========== 路径函数（全部改用软启动） ========== */

void Route_ToBedroom(void)
{
	Soft_Forward(CAR_SPEED);   Delay_ms(FORWARD_TIME_2S);
	Soft_Stop();                Delay_ms(STOP_GAP_MS);
	Soft_TurnLeft(CAR_SPEED);  Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                Delay_ms(STOP_GAP_MS);
	Soft_Forward(CAR_SPEED);   Delay_ms(FORWARD_TIME_1S);
	Soft_Stop();
}

void Route_ToLivingRoom(void)
{
	Soft_Forward(CAR_SPEED);    Delay_ms(FORWARD_TIME_2S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnRight(CAR_SPEED);  Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Forward(CAR_SPEED);    Delay_ms(FORWARD_TIME_1S);
	Soft_Stop();
}

void Route_ToKitchen(void)
{
	Soft_Forward(CAR_SPEED);    Delay_ms(FORWARD_TIME_2S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnLeft(CAR_SPEED);   Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Forward(CAR_SPEED);    Delay_ms(FORWARD_TIME_1S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnRight(CAR_SPEED);  Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Forward(CAR_SPEED);    Delay_ms(FORWARD_TIME_1S);
	Soft_Stop();
}

void Route_BackFromBedroom(void)
{
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_1S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnRight(CAR_SPEED);  Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_2S);
	Soft_Stop();
}

void Route_BackFromLivingRoom(void)
{
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_1S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnLeft(CAR_SPEED);   Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_2S);
	Soft_Stop();
}

void Route_BackFromKitchen(void)
{
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_1S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnLeft(CAR_SPEED);   Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_1S);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_TurnRight(CAR_SPEED);  Delay_ms(TURN_90_TIME_MS);
	Soft_Stop();                 Delay_ms(STOP_GAP_MS);
	Soft_Backward(CAR_SPEED);   Delay_ms(BACKWARD_TIME_2S);
	Soft_Stop();
}

/* ========== 主函数 ========== */

int main(void)
{
	NVIC_PriorityGroupConfig(NVIC_PriorityGroup_2);
	Usart1_Init();
	LED_Init();
	ESP8266_Init();
	Key_Init();
	Motor_Init();

	/* 开机后自动发起TCP连接 */
	Delay_ms(3000);
	ConnectTCP_Server();

	uint8_t  cmdWait = 1;     // 状态机: 1=等'@', 0=等命令字符
	uint32_t idleCnt  = 0;     // 空闲计数器,用于自动重连

	while(1)
	{
		idleCnt++;

		KeyNum = Key_GetNum();
		if (KeyNum == 1)
		{
			ConnectTCP_Server();
			idleCnt = 0;  // 手动重连后清零
		}

		/* 约5秒无指令自动重连 */
		if (idleCnt > 5000000)
		{
			idleCnt = 0;
			ConnectTCP_Server();
		}

		if (Usart1_GetRxFlag())
		{
			RxData = Usart1_GetRxData();

			if (cmdWait)
			{
				if (RxData == '@') cmdWait = 0;
			}
			else
			{
				cmdWait = 1;
				idleCnt = 0;  // 收到有效命令,重置空闲计数

				switch (RxData)
				{
					case 'F': Soft_Forward(CAR_SPEED);    break;
					case 'B': Soft_Backward(CAR_SPEED);   break;
					case 'L': Soft_TurnLeft(CAR_SPEED);   break;
					case 'R': Soft_TurnRight(CAR_SPEED);  break;
					case 'l': Car_TransLeft(CAR_SPEED);   break;
					case 'r': Car_TransRight(CAR_SPEED);  break;
					case 'S': Soft_Stop();                 break;

					case '1': Route_ToBedroom();       break;
					case '2': Route_ToLivingRoom();    break;
					case '3': Route_ToKitchen();       break;

					case '4': Route_BackFromBedroom();    break;
					case '5': Route_BackFromLivingRoom(); break;
					case '6': Route_BackFromKitchen();    break;

					default: break;
				}
			}
		}
	}
}
