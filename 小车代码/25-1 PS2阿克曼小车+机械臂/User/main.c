#include "stm32f10x.h"                  // Device header
#include "Delay.h"
#include "Motor.h"
#include "PS2.h"
#include "LED.h"
#include "Servo.h"

#define UNIT_PWM 2

uint8_t KeyNum;
uint8_t PS2_Mode,Last_PS2_Mode;
uint8_t Arc_Pwm,Arc_LeftLimit,Arc_RightLimit;
int main(void)
{
	NVIC_PriorityGroupConfig(NVIC_PriorityGroup_2);
	PS2_Init();
	LED_Init();
	Motor_Init();
	Servo_Init();
	
	Arc_Pwm = Arc_Servo_Param_Get(SERVO_MIDDLE);
	Arc_LeftLimit = Arc_Servo_Param_Get(SERVO_LEFT_LIMIT);
	Arc_RightLimit = Arc_Servo_Param_Get(SERVO_RIGHT_LIMIT);
	
	while(1)
	{	
		KeyNum = ps2_key_serch();
		PS2_Mode = ps2_mode_get();
		
		if (PS2_Mode != Last_PS2_Mode)
		{
			Car_Forward(0);
	    Arc_Pwm = Arc_Servo_Param_Get(SERVO_MIDDLE);
		  Arc_ServoPwm_Set(Arc_Pwm);
		}
		
		if (PS2_Mode == PSB_REDLIGHT_MODE)
		{
			unsigned char ps2_lx,ps2_ly;
			
			
			//阿克曼舵机控制
			ps2_lx = ps2_get_anolog_data(PSS_LX);
			Arc_Pwm = (unsigned int)(ps2_lx/255.0f * (Arc_RightLimit - Arc_LeftLimit) + Arc_LeftLimit);
			Arc_ServoPwm_Set(Arc_Pwm);
			
			//电机控制
			ps2_ly = ps2_get_anolog_data(PSS_LY);
			if ( ps2_ly <= 0x6f)
			{
				Car_Forward(1000);
			}
			else if (ps2_ly >= 0x8f)
			{
				Car_Backward(1000);
			}
			else
			{
					Car_Forward(0);				
			}
			
			//机械臂控制
			
		}	
		else if (PS2_Mode == PSB_GREENLIGHT_MODE)
		{
			if (KeyNum)
			{
				if (ps2_get_key_state(PSB_PAD_UP) || ps2_get_key_state(PSB_L1))
				{
					Car_Forward(1000);
				}
				else if (ps2_get_key_state(PSB_PAD_DOWN) || ps2_get_key_state(PSB_L2))
				{
					Car_Backward(1000);
				}
				else
				{
					Car_Forward(0);
				}
				
			  if (ps2_get_key_state(PSB_PAD_LEFT))
				{
					Arc_Pwm -= UNIT_PWM;
					//限幅
					if(Arc_Pwm < Arc_LeftLimit)
					{
						Arc_Pwm = Arc_LeftLimit;
					}
					else if(Arc_Pwm > Arc_RightLimit)
					{
						Arc_Pwm = Arc_RightLimit;
					}
					Arc_ServoPwm_Set(Arc_Pwm);
				}
				else if (ps2_get_key_state(PSB_PAD_RIGHT))
				{
					Arc_Pwm += UNIT_PWM;
					//限幅
					if(Arc_Pwm < Arc_LeftLimit)
					{
						Arc_Pwm = Arc_LeftLimit;
					}
					else if(Arc_Pwm > Arc_RightLimit)
					{
						Arc_Pwm = Arc_RightLimit;
					}
					Arc_ServoPwm_Set(Arc_Pwm);
				}			
				
				//机械臂控制
				if (ps2_get_key_state(PSB_PINK))
				{
					RobotArm_DropHand(UNIT_PWM);
				}
				else if(ps2_get_key_state(PSB_RED))
				{
					RobotArm_RaiseHand(UNIT_PWM);
				}
				else if(ps2_get_key_state(PSB_GREEN))
				{
					RobotArm_StrechHand(UNIT_PWM);
				}
				else if(ps2_get_key_state(PSB_BLUE))
				{
					RobotArm_ShinkHand(UNIT_PWM);
				}
				else if(ps2_get_key_state(PSB_R1))
				{
					RobotArm_ShakeHand(UNIT_PWM);
				}
				else if(ps2_get_key_state(PSB_R2))
				{
					RobotArm_LetHand(UNIT_PWM);
				}
			}
			else
			{
				Car_Forward(0);
			}
		}
		else
		{
			Car_Forward(0);
	    Arc_Pwm = Arc_Servo_Param_Get(SERVO_MIDDLE);
		  Arc_ServoPwm_Set(Arc_Pwm);
		}
		Last_PS2_Mode = PS2_Mode;
		Delay_ms(20);
	}	
}


