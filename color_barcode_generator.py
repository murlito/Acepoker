#!/usr/bin/env python3
"""
Генератор ЦВЕТНЫХ круглых кодов с 4 ЦВЕТАМИ
для игральных карт (52 карты).

НОВАЯ СИСТЕМА С ЦВЕТАМИ:
- 4 цвета = 2 бита на точку
- Всего 6 точек (вместо 12!)
- В 2 РАЗА БЫСТРЕЕ детекция!

Цвета:
- Черный (00)
- Красный (01)  
- Синий (10)
- Зеленый (11)

Дизайн:
- Белый круг с черным контуром
- 6 ЦВЕТНЫХ точек по кругу
- 2 кольца: внешнее (4), внутреннее (2)
- Черный квадрат вверху (ориентация)

Автор: Replit Agent
Дата: 10.11.2025
"""

from PIL import Image, ImageDraw
import os
import math

# Константы
CODE_SIZE = 400  
OUTER_RADIUS = 180  
DOT_RADIUS = 22  # Чуть больше для цветных точек
BORDER_WIDTH = 6  
SECRET_KEY = 45  

# Метка ориентации
ORIENTATION_MARKER_SIZE = 40  

# 4 ЦВЕТА (RGB)
COLORS = {
    0: (0, 0, 0),        # 00 = Черный
    1: (255, 0, 0),      # 01 = Красный
    2: (0, 0, 255),      # 10 = Синий
    3: (0, 255, 0),      # 11 = Зеленый
}

COLOR_NAMES = {
    0: "Black",
    1: "Red",
    2: "Blue", 
    3: "Green"
}

# Позиции 6 точек (радиус, угол)
# Внешний круг: 4 точки, Внутренний: 2 точки
DOT_POSITIONS = [
    # Внешнее кольцо (4 точки на радиусе 140px)
    (140, 0),      # Точка 0: 0° (биты 0-1)
    (140, 90),     # Точка 1: 90° (биты 2-3)
    (140, 180),    # Точка 2: 180° (биты 4-5)
    (140, 270),    # Точка 3: 270° (биты 6-7)
    
    # Внутреннее кольцо (2 точки на радиусе 70px)
    (70, 45),      # Точка 4: 45° (биты 8-9)
    (70, 225),     # Точка 5: 225° (биты 10-11)
]

# Карты
RANKS = ['A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K']
SUITS = ['S', 'H', 'D', 'C']


def card_to_id(rank, suit):
    """Преобразует карту в ID (0-51)"""
    rank_idx = RANKS.index(rank)
    suit_idx = SUITS.index(suit)
    return suit_idx * 13 + rank_idx


def encode_data_color(card_id, secret_key):
    """
    Кодирует ID в 12 бит (6 цветных точек)
    Биты 0-1: маркер (11 = зеленый)
    Биты 2-7: зашифрованный ID (6 бит)
    Биты 8-11: контрольная сумма (4 бита)
    
    Возвращает список из 6 цветов (0-3)
    """
    # Шифруем ID
    encrypted_id = card_id ^ secret_key
    
    # Формируем 12 бит
    bits = []
    
    # Маркер: 11 (зеленый)
    bits.extend([1, 1])
    
    # ID (6 бит)
    for i in range(5, -1, -1):
        bits.append((encrypted_id >> i) & 1)
    
    # Контрольная сумма (4 бита)
    checksum = bin(encrypted_id).count('1') % 16
    for i in range(3, -1, -1):
        bits.append((checksum >> i) & 1)
    
    # Преобразуем 12 бит в 6 цветов (по 2 бита на цвет)
    colors = []
    for i in range(0, 12, 2):
        color_code = (bits[i] << 1) | bits[i + 1]
        colors.append(color_code)
    
    return colors


def generate_color_barcode(rank, suit, secret_key=SECRET_KEY):
    """
    Генерирует круглый код с ЦВЕТНЫМИ точками
    """
    card_id = card_to_id(rank, suit)
    dot_colors = encode_data_color(card_id, secret_key)
    
    # Создаём изображение
    img = Image.new('RGB', (CODE_SIZE, CODE_SIZE), 'white')
    draw = ImageDraw.Draw(img)
    
    center_x = CODE_SIZE // 2
    center_y = CODE_SIZE // 2
    
    # Рисуем белый круг с черным контуром
    draw.ellipse(
        [center_x - OUTER_RADIUS, center_y - OUTER_RADIUS,
         center_x + OUTER_RADIUS, center_y + OUTER_RADIUS],
        fill='white',
        outline='black',
        width=BORDER_WIDTH
    )
    
    # Рисуем 6 ЦВЕТНЫХ точек
    for i, (radius, angle_deg) in enumerate(DOT_POSITIONS):
        color_code = dot_colors[i]
        
        # Вычисляем координаты
        angle_rad = math.radians(angle_deg)
        x = center_x + radius * math.cos(angle_rad)
        y = center_y + radius * math.sin(angle_rad)
        
        # RGB цвет
        color_rgb = COLORS[color_code]
        
        # Рисуем цветную точку
        draw.ellipse(
            [x - DOT_RADIUS, y - DOT_RADIUS,
             x + DOT_RADIUS, y + DOT_RADIUS],
            fill=color_rgb,
            outline='black',
            width=3
        )
    
    # Черный квадрат вверху (ориентация)
    marker_x = center_x
    marker_y = center_y - OUTER_RADIUS + BORDER_WIDTH + 5
    draw.rectangle(
        [marker_x - ORIENTATION_MARKER_SIZE // 2, 
         marker_y - ORIENTATION_MARKER_SIZE // 2,
         marker_x + ORIENTATION_MARKER_SIZE // 2, 
         marker_y + ORIENTATION_MARKER_SIZE // 2],
        fill='black',
        outline='black'
    )
    
    return img


def generate_all_color_barcodes(output_dir='color_barcodes'):
    """Генерирует цветные коды для всех 52 карт"""
    os.makedirs(output_dir, exist_ok=True)
    
    print(f"🎨 Генерация ЦВЕТНЫХ кодов для 52 карт...")
    print(f"🔐 Секретный ключ: {SECRET_KEY}")
    print(f"🎨 Цвета: Черный(00), Красный(01), Синий(10), Зеленый(11)")
    print(f"⚡ Всего 6 точек вместо 12!")
    print()
    
    count = 0
    for suit in SUITS:
        for rank in RANKS:
            card_name = f"{rank}{suit}"
            card_id = card_to_id(rank, suit)
            
            # Генерируем
            img = generate_color_barcode(rank, suit)
            
            # Сохраняем
            filename = os.path.join(output_dir, f"{card_name}.png")
            img.save(filename)
            
            # Информация
            colors = encode_data_color(card_id, SECRET_KEY)
            color_str = ' '.join([COLOR_NAMES[c][0] for c in colors])
            print(f"✅ {card_name:4s} | ID={card_id:2d} | Цвета: {color_str}")
            
            count += 1
    
    print()
    print(f"🎉 Готово! {count} цветных кодов в '{output_dir}/'")
    print(f"📏 Размер: {CODE_SIZE}x{CODE_SIZE}px")
    print()
    print("📋 Инструкция:")
    print("1. Распечатайте на ЦВЕТНОМ принтере")
    print("2. Размер кода: 5-7 см")
    print("3. Приклейте в центр карт")
    print("4. Система распознает В 2 РАЗА БЫСТРЕЕ!")


if __name__ == '__main__':
    # Сохраняем ключ
    with open('SECRET_KEY.txt', 'w') as f:
        f.write(str(SECRET_KEY))
    
    # Генерируем все
    generate_all_color_barcodes()
