#!/usr/bin/env python3
"""
Генератор КРУГЛЫХ "QR-кодов" с ТОЧКАМИ
для игральных карт (52 карты).

Дизайн:
- БОЛЬШОЙ белый круг с черным контуром
- 12 черных/белых ТОЧЕК расположены по кругу
- 3 кольца: внешнее (6), среднее (4), внутреннее (2)
- Черная точка = 1, Белая точка = 0

Простой и надежный для камеры!

Автор: Replit Agent
Дата: 08.11.2025
"""

from PIL import Image, ImageDraw
import os
import math

# Константы
CODE_SIZE = 400  # Размер изображения
OUTER_RADIUS = 180  # Радиус большого круга
DOT_RADIUS = 18  # Радиус каждой точки (большие точки!)
BORDER_WIDTH = 6  # Контур
SECRET_KEY = 45  # Ключ шифрования

# МЕТКА ОРИЕНТАЦИИ (черный квадрат вверху)
ORIENTATION_MARKER_SIZE = 40  # Размер квадрата (увеличен для лучшей детекции!)

# Расположение точек (3 кольца, 12 точек)
# Позиции от КРАЯ к центру, по часовой стрелке
DOT_POSITIONS = [
    # Внешнее кольцо (6 точек на радиусе 140px)
    (140, 0),    # Бит 0: 0°
    (140, 60),   # Бит 1: 60°
    (140, 120),  # Бит 2: 120°
    (140, 180),  # Бит 3: 180°
    (140, 240),  # Бит 4: 240°
    (140, 300),  # Бит 5: 300°
    
    # Среднее кольцо (4 точки на радиусе 90px)
    (90, 45),    # Бит 6: 45°
    (90, 135),   # Бит 7: 135°
    (90, 225),   # Бит 8: 225°
    (90, 315),   # Бит 9: 315°
    
    # Внутреннее кольцо (2 точки на радиусе 45px)
    (45, 90),    # Бит 10: 90°
    (45, 270),   # Бит 11: 270°
]

# Карты
RANKS = ['A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K']
SUITS = ['S', 'H', 'D', 'C']


def card_to_id(rank, suit):
    """Преобразует карту в ID (0-51)"""
    rank_idx = RANKS.index(rank)
    suit_idx = SUITS.index(suit)
    return suit_idx * 13 + rank_idx


def encode_data(card_id, secret_key):
    """
    Кодирует ID в 12 бит с шифрованием
    Биты 0-2: маркер (111)
    Биты 3-8: зашифрованный ID (6 бит)
    Биты 9-11: контрольная сумма (3 бита)
    """
    # Шифруем
    encrypted_id = card_id ^ secret_key
    
    # Маркер
    bits = [1, 1, 1]
    
    # ID (6 бит)
    for i in range(5, -1, -1):
        bits.append((encrypted_id >> i) & 1)
    
    # Чексумма
    checksum = bin(encrypted_id).count('1') % 8
    for i in range(2, -1, -1):
        bits.append((checksum >> i) & 1)
    
    return bits


def generate_dot_barcode(rank, suit, secret_key=SECRET_KEY):
    """
    Генерирует круглый код с ТОЧКАМИ
    """
    card_id = card_to_id(rank, suit)
    bits = encode_data(card_id, secret_key)
    
    # Создаём изображение
    img = Image.new('RGB', (CODE_SIZE, CODE_SIZE), 'white')
    draw = ImageDraw.Draw(img)
    
    center_x = CODE_SIZE // 2
    center_y = CODE_SIZE // 2
    
    # Рисуем БОЛЬШОЙ белый круг с контуром
    draw.ellipse(
        [center_x - OUTER_RADIUS, center_y - OUTER_RADIUS,
         center_x + OUTER_RADIUS, center_y + OUTER_RADIUS],
        fill='white',
        outline='black',
        width=BORDER_WIDTH
    )
    
    # Рисуем 12 точек
    for i, (radius, angle_deg) in enumerate(DOT_POSITIONS):
        bit = bits[i]
        
        # Вычисляем координаты точки
        angle_rad = math.radians(angle_deg)
        x = center_x + radius * math.cos(angle_rad)
        y = center_y + radius * math.sin(angle_rad)
        
        # Цвет: черный для 1, белый для 0
        color = 'black' if bit == 1 else 'white'
        
        # Рисуем точку
        draw.ellipse(
            [x - DOT_RADIUS, y - DOT_RADIUS,
             x + DOT_RADIUS, y + DOT_RADIUS],
            fill=color,
            outline='black',  # Контур у всех точек
            width=2
        )
    
    # МЕТКА ОРИЕНТАЦИИ: черный квадрат ВВЕРХУ круга (0° = вверх)
    marker_x = center_x
    marker_y = center_y - OUTER_RADIUS + BORDER_WIDTH + 5  # Чуть ниже контура
    draw.rectangle(
        [marker_x - ORIENTATION_MARKER_SIZE // 2, 
         marker_y - ORIENTATION_MARKER_SIZE // 2,
         marker_x + ORIENTATION_MARKER_SIZE // 2, 
         marker_y + ORIENTATION_MARKER_SIZE // 2],
        fill='black',
        outline='black'
    )
    
    return img


def generate_all_barcodes(output_dir='dot_barcodes'):
    """Генерирует коды для всех 52 карт"""
    os.makedirs(output_dir, exist_ok=True)
    
    print(f"🎴 Генерация КРУГЛЫХ кодов с ТОЧКАМИ для 52 карт...")
    print(f"🔐 Секретный ключ: {SECRET_KEY}")
    print(f"⚫ Черная точка = 1, Белая точка = 0")
    print()
    
    count = 0
    for suit in SUITS:
        for rank in RANKS:
            card_name = f"{rank}{suit}"
            card_id = card_to_id(rank, suit)
            
            # Генерируем
            img = generate_dot_barcode(rank, suit)
            
            # Сохраняем
            filename = os.path.join(output_dir, f"{card_name}.png")
            img.save(filename)
            
            # Информация
            bits = encode_data(card_id, SECRET_KEY)
            print(f"✅ {card_name:4s} | ID={card_id:2d} | Bits={''.join(map(str, bits))}")
            
            count += 1
    
    print()
    print(f"🎉 Готово! {count} кодов в '{output_dir}/'")
    print(f"📏 Размер: {CODE_SIZE}x{CODE_SIZE}px")
    print()
    print("📋 Инструкция:")
    print("1. Распечатайте коды (2-3 см)")
    print("2. Приклейте в центр карт")
    print("3. Камера легко распознает!")


if __name__ == '__main__':
    # Сохраняем ключ
    with open('SECRET_KEY.txt', 'w') as f:
        f.write(str(SECRET_KEY))
    
    # Генерируем все
    generate_all_barcodes()
